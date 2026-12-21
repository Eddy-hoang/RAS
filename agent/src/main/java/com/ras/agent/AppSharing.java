package com.ras.agent;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.ptr.IntByReference;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

final class AppSharing {
    record App(long pid, long started, String name) {}

    @FunctionalInterface
    interface Sender {
        void send(String name) throws IOException;
    }

    private Set<App> previous;
    private volatile boolean stopped;

    boolean isStopped() {
        return stopped;
    }

    void stop() {
        stopped = true;
    }

    void accept(Set<App> current, Sender sender) throws IOException {
        if (previous != null) {
            for (App app : current) {
                if (stopped) return;
                if (!previous.contains(app)) sender.send(app.name());
            }
        }
        previous = current;
    }

    void start(Sender sender, Runnable ready, Runnable failed) {
        Thread.startVirtualThread(() -> {
            try {
                accept(visibleApps(), sender);
                SwingUtilities.invokeLater(ready);
                while (!stopped) {
                    Thread.sleep(1000);
                    if (stopped) return;
                    accept(visibleApps(), sender);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                SwingUtilities.invokeLater(failed);
            } catch (IOException | RuntimeException | LinkageError e) {
                SwingUtilities.invokeLater(failed);
            }
        });
    }

    private static Set<App> visibleApps() throws IOException {
        var windows = User32.INSTANCE;
        Set<Long> ids = new HashSet<>();
        var pid = new IntByReference();
        boolean ok = windows.EnumWindows((handle, data) -> {
            if (windows.IsWindowVisible(handle) && windows.GetWindowTextLength(handle) > 0
                    && windows.GetWindowThreadProcessId(handle, pid) != 0) {
                ids.add(Integer.toUnsignedLong(pid.getValue()));
            }
            return true;
        }, null);
        if (!ok) throw new IOException("Could not read desktop windows");
        ids.remove(ProcessHandle.current().pid());
        Set<App> apps = new HashSet<>();
        for (long id : ids) {
            var info = ProcessHandle.of(id).map(ProcessHandle::info).orElse(null);
            if (info == null || info.command().isEmpty()) continue;
            String name = Path.of(info.command().get()).getFileName().toString();
            if (name.length() <= 120) {
                apps.add(new App(id, info.startInstant().map(java.time.Instant::toEpochMilli).orElse(0L), name));
            }
        }
        return apps;
    }
}
