package com.ras.agent;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AppSharingTest {
    @Test
    void sharesNewAppsOnceAndRecognizesRelaunchEvenWithReusedPid() throws IOException {
        var session = new AppSharing();
        var sent = new ArrayList<String>();
        var existing = new AppSharing.App(10, 1, "existing.exe");
        var editor = new AppSharing.App(11, 2, "editor.exe");
        session.accept(Set.of(existing), sent::add);
        assertTrue(sent.isEmpty());
        session.accept(Set.of(existing, editor), sent::add);
        session.accept(Set.of(editor), sent::add);
        assertEquals(List.of("editor.exe"), sent);
        session.accept(Set.of(new AppSharing.App(11, 3, "editor.exe")), sent::add);
        assertEquals(List.of("editor.exe", "editor.exe"), sent);
    }

    @Test
    void stopCancelsRemainingReportsAndRestartTakesFreshBaseline() throws IOException {
        var session = new AppSharing();
        var apps = Set.of(new AppSharing.App(1, 1, "one.exe"), new AppSharing.App(2, 2, "two.exe"));
        var sent = new ArrayList<String>();
        session.accept(Set.of(), sent::add);
        session.accept(apps, name -> {
            sent.add(name);
            session.stop();
        });
        session.accept(Set.of(new AppSharing.App(3, 3, "three.exe")), sent::add);
        new AppSharing().accept(apps, sent::add);
        assertEquals(1, sent.size());
    }
}
