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
    private static void send(OutputStream out, String name, long elapsed) throws IOException {
        var usage = new History.Usage(name, elapsed);
        FrameCodec.writeFrame(out, new Frame(FrameType.DATA,
                CommandType.APPLICATION_USAGE, JsonCodec.toJsonBytes(usage)));
    }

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
        JButton share = new JButton("Share all app history for this session");
        String destination = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
        JLabel sharingStatus = new JLabel("Share newly opened Windows app names with " + destination);
        AppSharing[] current = {null};
        JPanel manual = new JPanel(new BorderLayout(10, 10));
        manual.add(note, BorderLayout.NORTH);
        manual.add(apps, BorderLayout.CENTER);
        manual.add(refresh, BorderLayout.EAST);
        manual.add(toggle, BorderLayout.SOUTH);
        Runnable stop = () -> {
            if (current[0] != null) current[0].stop();
            current[0] = null;
            window.setTitle("RAS | Share app runtime");
            sharingStatus.setText("Sharing off. Share new app names with " + destination);
            share.setText("Share all app history for this session");
            manual.setVisible(true);
        };
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                stop.run();
            }
        });
        share.addActionListener(e -> {
            if (current[0] != null) {
                stop.run();
                return;
            }
            AppSharing session = new AppSharing();
            current[0] = session;
            manual.setVisible(false);
            window.setTitle("RAS | Sharing app history with " + destination);
            share.setText("Stop sharing");
            sharingStatus.setText("Preparing app sharing with " + destination);
            session.start(name -> {
                synchronized (out) {
                    if (!session.isStopped() && !socket.isClosed()) send(out, name, 0);
                }
            }, () -> {
                if (current[0] == session) sharingStatus.setText("Sharing new app names with " + destination);
            }, () -> {
                if (current[0] != session) return;
                stop.run();
                sharingStatus.setText("Sharing failed. Check Windows and the connection to " + destination);
            });
        });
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
                share.setEnabled(false);
                apps.setEnabled(false);
                refresh.setEnabled(false);
                toggle.setText("Stop and share");
                note.setText("Stop or app exit sends runtime. Close this window to cancel.");
            } else {
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start[0]);
                toggle.setEnabled(false);
                Thread.startVirtualThread(() -> {
                    try {
                        synchronized (out) {
                            send(out, app.name(), elapsed);
                        }
                        SwingUtilities.invokeLater(() -> note.setText("Sent " + app.name() + " runtime to server."));
                    } catch (IOException error) {
                        SwingUtilities.invokeLater(() -> note.setText("Could not send report."));
                    } finally {
                        SwingUtilities.invokeLater(() -> {
                            apps.setEnabled(true);
                            share.setEnabled(true);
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
                stop.run();
                window.dispose();
            } else if (!apps.isEnabled() && toggle.isEnabled()
                    && !((App) apps.getSelectedItem()).process().isAlive()) {
                toggle.doClick();
            }
        });
        note.setText("Start to share the app name and runtime on stop or exit with " + socket.getInetAddress().getHostAddress());
        if (System.getProperty("os.name").startsWith("Windows")) {
            JPanel automatic = new JPanel(new BorderLayout(8, 8));
            automatic.add(sharingStatus, BorderLayout.NORTH);
            automatic.add(share, BorderLayout.CENTER);
            automatic.add(new JLabel("Server stores names and receipt times for 30 days. Close to stop."), BorderLayout.SOUTH);
            panel.add(automatic, BorderLayout.NORTH);
            manual.setBorder(BorderFactory.createTitledBorder("Or share one app's runtime"));
        }
        panel.add(manual, BorderLayout.CENTER);
        window.setContentPane(panel);
        window.pack();
        window.setLocationByPlatform(true);
        window.setVisible(true);
        timer.start();
    }
}
