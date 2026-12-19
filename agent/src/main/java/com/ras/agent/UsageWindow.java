package com.ras.agent;

import com.ras.common.dto.History;
import com.ras.common.protocol.CommandType;
import com.ras.common.protocol.Frame;
import com.ras.common.protocol.FrameCodec;
import com.ras.common.protocol.FrameType;
import com.ras.common.serialization.JsonCodec;

import javax.swing.*;
import java.awt.BorderLayout;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

final class UsageWindow {
    private record App(ProcessHandle process, String name) {
        public String toString() {
            return name + "  (" + process.pid() + ")";
        }
    }

    static void open(Socket socket, OutputStream out) {
        JFrame window = new JFrame("RAS | Share app runtime");
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JLabel note = new JLabel();
        JComboBox<App> apps = new JComboBox<>();
        JButton refresh = new JButton("Reload apps");
        JButton toggle = new JButton("Start timer");
        Runnable reload = () -> {
            apps.removeAllItems();
            ProcessHandle.allProcesses()
                    .flatMap(p -> p.info().command().stream().map(path -> new App(p, Path.of(path).getFileName().toString())))
                    .filter(app -> app.name().length() <= 120)
                    .sorted(java.util.Comparator.comparing(App::name, String.CASE_INSENSITIVE_ORDER))
                    .forEach(apps::addItem);
            toggle.setEnabled(apps.getItemCount() > 0);
        };
        refresh.addActionListener(e -> reload.run());
        reload.run();
        long[] start = {0};
        toggle.addActionListener(e -> {
            App app = (App) apps.getSelectedItem();
            if (app == null) return;
            if (apps.isEnabled()) {
                if (!app.process().isAlive()) {
                    note.setText("App closed. Reload and select a running app.");
                    return;
                }
                start[0] = System.nanoTime();
                apps.setEnabled(false);
                refresh.setEnabled(false);
                toggle.setText("Stop and share");
                note.setText("Stop or app exit sends runtime. Close this window to cancel.");
            } else {
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start[0]);
                toggle.setEnabled(false);
                Thread.startVirtualThread(() -> {
                    try {
                        var usage = new History.Usage(app.name(), elapsed);
                        synchronized (out) {
                            FrameCodec.writeFrame(out, new Frame(FrameType.DATA,
                                    CommandType.APPLICATION_USAGE, JsonCodec.toJsonBytes(usage)));
                        }
                        SwingUtilities.invokeLater(() -> note.setText("Sent " + app.name() + " runtime to server."));
                    } catch (IOException error) {
                        SwingUtilities.invokeLater(() -> note.setText("Could not send report."));
                    } finally {
                        SwingUtilities.invokeLater(() -> {
                            apps.setEnabled(true);
                            refresh.setEnabled(true);
                            toggle.setText("Start timer");
                            toggle.setEnabled(true);
                        });
                    }
                });
            }
        });
        Timer timer = new Timer(500, e -> {
            if (socket.isClosed() || !window.isDisplayable()) {
                ((Timer) e.getSource()).stop();
                window.dispose();
            } else if (!apps.isEnabled() && toggle.isEnabled()
                    && !((App) apps.getSelectedItem()).process().isAlive()) {
                toggle.doClick();
            }
        });
        note.setText("Start to share the app name and runtime on stop or exit with " + socket.getInetAddress().getHostAddress());
        panel.add(note, BorderLayout.NORTH);
        panel.add(apps, BorderLayout.CENTER);
        panel.add(refresh, BorderLayout.EAST);
        panel.add(toggle, BorderLayout.SOUTH);
        window.setContentPane(panel);
        window.pack();
        window.setLocationByPlatform(true);
        window.setVisible(true);
        timer.start();
    }
}
