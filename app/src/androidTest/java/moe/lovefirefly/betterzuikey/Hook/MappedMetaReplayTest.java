package moe.lovefirefly.betterzuikey.Hook;
import android.view.KeyEvent;
import org.junit.Test;
import moe.lovefirefly.betterzuikey.Config.Config;
import moe.lovefirefly.betterzuikey.Config.ConfigResolver;
import static org.junit.Assert.*;

public class MappedMetaReplayTest {
    private static final class RecordingContext extends HookContext {
        final java.util.List<String> output = new java.util.ArrayList<>();
        final java.util.List<Integer> states = new java.util.ArrayList<>();
        RecordingContext(Config config) {
            super(config, new ConfigResolver(config), new FnKeyManager(config, null), null, null);
        }
        @Override void emitMappedPrefixDown(moe.lovefirefly.betterzuikey.MetaKeyMap map) {
            output.add("prefix-down");
        }
        @Override void emitMappedPrefixUp(moe.lovefirefly.betterzuikey.MetaKeyMap map) {
            output.add("prefix-up");
        }
        @Override void emitMappedCompanion(KeyEvent event, int state) {
            output.add(event.getKeyCode() + (event.getAction() == KeyEvent.ACTION_DOWN ? "-down" : "-up"));
            states.add(state);
        }
    }

    private static KeyEvent physical(int code, boolean down, int state) {
        return new KeyEvent(10L, 20L, down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                code, 0, state, 9, 18, 0);
    }

    private RecordingContext pendingContext() {
        Config config = new Config();
        config.zuxKeyboardFuncEnabled = true;
        config.switchWinE = Config.SwitchState.OFF;
        RecordingContext ctx = new RecordingContext(config);
        ctx.metaSession.begin(physical(KeyEvent.KEYCODE_META_LEFT, true, KeyEvent.META_META_ON));
        ctx.metaSession.mappedOutputMap = moe.lovefirefly.betterzuikey.MetaKeyMap.of(
                KeyEvent.KEYCODE_GRAVE, KeyEvent.META_CTRL_RIGHT_ON | KeyEvent.META_ALT_RIGHT_ON, 41, true);
        ctx.metaSession.mappedOutputPending = true;
        ctx.metaSession.mappedSession = true;
        return ctx;
    }

    @Test
    public void mappedWinEHasOnePrefixAndCoherentCompanionState() {
        RecordingContext ctx = pendingContext();
        org.junit.Assert.assertTrue(ctx.output.isEmpty());
        assertTrue(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, true, KeyEvent.META_META_ON)));
        assertTrue(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, false, KeyEvent.META_META_ON)));
        ctx.releaseMappedMetaOutput(false);
        org.junit.Assert.assertEquals(java.util.Arrays.asList("prefix-down", "33-down", "33-up", "prefix-up"), ctx.output);
        int expected = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_RIGHT_ON
                | KeyEvent.META_ALT_ON | KeyEvent.META_ALT_RIGHT_ON;
        org.junit.Assert.assertEquals(java.util.Arrays.asList(expected, expected), ctx.states);
        ctx.metaSession.clear();
        assertFalse(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_CTRL_LEFT, true, KeyEvent.META_CTRL_ON)));
        assertFalse(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_SPACE, true, KeyEvent.META_CTRL_ON)));
    }

    @Test
    public void companionReleaseIsOwnedAfterMetaRelease() {
        RecordingContext ctx = pendingContext();
        ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, true, KeyEvent.META_META_ON));
        ctx.releaseMappedMetaOutput(false);
        ctx.metaSession.clear();
        assertTrue(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, false, 0)));
        org.junit.Assert.assertEquals(0, (int) ctx.states.get(ctx.states.size() - 1));
        assertFalse(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, true, 0)));
    }

    @Test
    public void configuredPriorityCancelsPrefixBeforeAnythingIsEmitted() {
        RecordingContext ctx = pendingContext();
        ctx.cfg.switchWinE = Config.SwitchState.ON;
        ctx.cfg.overrideWinE = Config.OverrideMode.ZUI;
        assertFalse(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, true, KeyEvent.META_META_ON)));
        org.junit.Assert.assertTrue(ctx.output.isEmpty());
        org.junit.Assert.assertNull(ctx.metaSession.mappedOutputMap);
    }
    @Test
    public void physicalPrefixModifierCannotReleaseMappedPrefix() {
        RecordingContext ctx = pendingContext();
        assertTrue(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_CTRL_RIGHT, true,
                KeyEvent.META_META_ON | KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_RIGHT_ON)));
        assertTrue(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_CTRL_RIGHT, false,
                KeyEvent.META_META_ON)));
        assertEquals(java.util.Arrays.asList("prefix-down"), ctx.output);
        ctx.releaseMappedMetaOutput(false);
        assertEquals(java.util.Arrays.asList("prefix-down", "prefix-up"), ctx.output);
    }

    @Test
    public void hotReloadRetiresCapturedCompanionBeforePrefix() {
        RecordingContext ctx = pendingContext();
        ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, true, KeyEvent.META_META_ON));
        ctx.stopForHotReload();
        assertEquals(java.util.Arrays.asList("prefix-down", "33-down", "33-up", "prefix-up"), ctx.output);
        assertFalse(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, false, 0)));
    }
    @Test
    public void standaloneDoesNotEmitSpeculatively() throws Exception {
        Config config = new Config();
        config.zuxKeyboardFuncEnabled = true;
        config.metaSingleMapEnabled = true;
        config.metaSingleMap = moe.lovefirefly.betterzuikey.MetaKeyMap.of(
                KeyEvent.KEYCODE_GRAVE, KeyEvent.META_CTRL_RIGHT_ON | KeyEvent.META_ALT_RIGHT_ON,
                41, true).serialize();
        RecordingContext ctx = new RecordingContext(config);
        KeyEvent win = physical(KeyEvent.KEYCODE_META_LEFT, true, KeyEvent.META_META_ON);
        ctx.metaSession.begin(win);
        assertTrue(ctx.startMappedMetaOutput(win));
        // This exceeds the removed 80 ms decision window on the real device.
        Thread.sleep(150);
        assertTrue(ctx.metaSession.mappedOutputPending);
        assertFalse(ctx.metaSession.mappedOutputActive);
        assertTrue(ctx.output.isEmpty());
        ctx.releaseMappedMetaOutput(false);
    }
    @Test
    public void releaseTailCannotReassertAltFromActionSnapshot() {
        moe.lovefirefly.betterzuikey.MetaKeyMap map = moe.lovefirefly.betterzuikey.MetaKeyMap.of(
                KeyEvent.KEYCODE_GRAVE, KeyEvent.META_CTRL_RIGHT_ON | KeyEvent.META_ALT_RIGHT_ON, 41, true);
        java.util.List<KeyEvent> events = KeyInjector.createComboReleaseEvents(map, 9);
        assertEquals(3, events.size());
        assertEquals(KeyEvent.KEYCODE_ALT_RIGHT, events.get(0).getKeyCode());
        assertEquals(KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_RIGHT_ON, events.get(0).getMetaState());
        assertEquals(KeyEvent.KEYCODE_CTRL_RIGHT, events.get(1).getKeyCode());
        assertEquals(KeyEvent.KEYCODE_GRAVE, events.get(2).getKeyCode());
        for (KeyEvent event : events) {
            assertEquals(KeyEvent.ACTION_UP, event.getAction());
            assertFalse(event.isAltPressed());
        }
        assertEquals(0, events.get(1).getMetaState());
        assertEquals(0, events.get(2).getMetaState());
        assertEquals(41, events.get(2).getScanCode());
    }
    @Test
    public void leavingRemoteReleasesPrefixWithoutLosingSessionOwnership() {
        RecordingContext ctx = pendingContext();
        ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, true, KeyEvent.META_META_ON));
        ctx.onForegroundPackageChanged();
        assertEquals(java.util.Arrays.asList("prefix-down", "33-down", "prefix-up"), ctx.output);
        assertNull(ctx.metaSession.mappedOutputMap);
        assertFalse(ctx.metaSession.mappedOutputActive);
        assertTrue(ctx.metaSession.mappedSession);
        assertTrue(ctx.handleMappedMetaCompanion(physical(KeyEvent.KEYCODE_E, false, 0)));
        assertEquals(0, (int) ctx.states.get(ctx.states.size() - 1));
    }

    @Test
    public void prefixUsesSameReplayBoundaryAsCompanionKeys() {
        Config config = new Config();
        java.util.List<KeyEvent> emitted = new java.util.ArrayList<>();
        HookContext ctx = new HookContext(config, new ConfigResolver(config),
                new FnKeyManager(config, null), null, null) {
            @Override void emitMappedCompanion(KeyEvent event, int state) {
                emitted.add(event);
            }
        };
        moe.lovefirefly.betterzuikey.MetaKeyMap map = moe.lovefirefly.betterzuikey.MetaKeyMap.of(
                KeyEvent.KEYCODE_GRAVE, KeyEvent.META_CTRL_RIGHT_ON | KeyEvent.META_ALT_RIGHT_ON, 41, true);
        ctx.emitMappedPrefixDown(map);
        ctx.emitMappedPrefixUp(map);
        assertEquals(6, emitted.size());
        assertEquals(KeyEvent.KEYCODE_CTRL_RIGHT, emitted.get(0).getKeyCode());
        assertTrue(emitted.get(0).isCtrlPressed());
        assertEquals(KeyEvent.KEYCODE_ALT_RIGHT, emitted.get(3).getKeyCode());
        assertFalse(emitted.get(3).isAltPressed());
        assertEquals(KeyEvent.KEYCODE_GRAVE, emitted.get(5).getKeyCode());
        assertEquals(0, emitted.get(5).getMetaState());
    }
}
