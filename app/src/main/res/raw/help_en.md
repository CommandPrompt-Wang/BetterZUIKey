# BetterZUIKey Help

## 📖 Overview

BetterZUIKey is an Xposed module for customizing keyboard shortcut behavior on ZUI/ZUXOS systems.

With this module, you can:
- 🚫 Disable unwanted shortcuts
- 🔄 Switch shortcut behavior to AOSP native handling (bypass ZUI telemetry)
- 📱 Create per-app custom shortcut templates
- ⌨️ Virtual Fn keys (Win simulated Fn → F1~F12)
- 🔤 IME Enhancement (bind IME/language switching to physical key combos)
- ♿ AOSP accessibility switches (Bounce/Mouse/Sticky/Slow keys)
- 🔍 Search & filter shortcuts by name, state, and override mode

---

## 🏠 Home Page

The home page displays a **status card** showing real-time module health:

| Color | Status | Meaning |
|-------|--------|---------|
| 🟢 Green | Active + Root | Module correctly scoped to system framework, Root granted |
| 🟠 Amber | Active, No Root | Correct scope but no Root (some features limited) |
| 🟡 Yellow | Wrong Scope | Module loaded but not in system_server — set scope to **System Framework** in LSPosed |
| 🔴 Red | Inactive | Module not activated — check LSPosed Manager |

Other features:
- **Pull to refresh** to recheck module status and Root
- **Tap status card** to attempt opening LSPosed Manager
- **Amber warning bar** appears on errors — tap to copy error info

---

## ⌨️ Shortcuts

The **Shortcuts** tab lists all supported shortcuts with per-key override controls. See [Appendix A](#-appendix-a--shortcut-reference) for the full shortcut reference.

### 🔍 Search & Filter

- **Search**: keywords separated by spaces or `+` for AND-search. e.g. `Win + Ctrl` matches shortcuts containing both "Win" and "Ctrl".
- **Filter**: narrow by **system switch state** (ON/OFF/No Switch) and **override mode** (Keep Default / Use ZUX / Use AOSP / Off / Block).


### 🎯 Override Modes

Each shortcut can independently select one of the following modes:

| Mode | Description |
|------|-------------|
| **Keep Default** | Follow original ZUXOS behavior and system switch; some disabled system switches may still swallow keys |
| **Use ZUX** | Enable ZUX shortcut behavior, ignoring system switch state |
| **Use AOSP** | Block ZUX handling, delegate to Android native implementation |
| **Off** | Disable system shortcut interception, passing the key directly to the foreground app |
| **Block** | Consume the key event without any action; neither system nor app receives it |

#### 🔄 Auto Switch Toggle

When you change the dropdown from Keep Default, if the system switch exists and is OFF, the module will **automatically turn it ON**.

> 💡 **Keep all system switches ON** to ensure the module can intercept shortcuts. If a shortcut's system switch is OFF, your override setting may have no effect — ZUI won't deliver the event to the module at all.

**Exceptions (will not auto-toggle):**

| Shortcut | Reason |
|----------|--------|
| `Win + Alt + 3` (Bounce Keys) | Switch is a feature toggle (enables/disables the accessibility feature itself), not a shortcut interception switch |
| `Win + Alt + 4` (Mouse Keys) | Same as above |
| `Win + Alt + 5` (Sticky Keys) | Same as above |
| `Win + Alt + 6` (Slow Keys) | Same as above |
| Ctrl card | Switch controls "Long-press Ctrl", dropdown controls "Ctrl + /" — two independent functions |

**Smart keys (507 and 508):**

These do not use the five modes above. They have their own three options:

| Mode | Short press | Long press |
|------|-------------|------------|
| **Follow system** | Pass through to ZUI | Pass through to ZUI (system shortcut settings) |
| **Block** | No action | No action |
| **Run command…** | Run script | Open command editor |

**Long-press the card** to open the matching system keyboard shortcut settings page.

**Win long-press (Meta long-press):**

Also has its own options (not the five modes above):

| Mode | Description |
|------|-------------|
| **Keep default** | Pass through; system decides (voice assistant, etc.; may not fire on unsupported keyboards) |
| **Use ZUX** | Module handles voice assistant |
| **Block** | No action |
| **Run command…** | Win long-press (≥2s) runs script; select this mode or **long-press the card** to open the command editor |

If IME Enhancement binds Win long-press to switching while accepting text, IME switch (500ms) takes priority; the table above applies when not accepting text.

**Special case: Win single-press set to Off (pass-through)**

| Action | Foreground app | System |
|--------|----------------|--------|
| Quick tap on Win | Receives restored Meta down/up pair | Dock does not open |
| Unhandled Win + key (e.g. `Win+X`) | Receives full pass-through (including Win and the key) | No system action |
| Enabled Win shortcut (e.g. `Win+E` set to "Keep Default") | Depends on that shortcut's configuration | Standard shortcut logic (e.g. opens file manager) |
| Long-press Win | Receives nothing (no action) | Per the "Win long-press" table above |

> 💡 Unhandled `Win + X` combinations (where X represents any other key, not limited to letters) are cleanly passed through to the foreground app, making this ideal for environments like Termux-X11 that require full Win combinations.
>
> Most conventional apps do not respond to a standalone Win press. For remote desktop clients that cannot handle Win, the recommended solution is "Map to…" below: map `Win` to ``Ctrl+Alt+` `` on the tablet and map that combo back to `Win` on the remote host, using an app template for seamless forwarding.

**Special case: Win single-press set to "Map to…"**

Picking it opens a capture dialog; press the key or combo you want (single keys and combos alike, no modifier required). Keys that never reach the app window — brightness, `CapsLock`, a lone `Ctrl` / `Shift` — are caught by the module and reported, so they can be recorded too; `Win` itself cannot. Every key is swallowed by the module while recording, so nothing triggers a system action.

A tap on `Esc` / `Backspace` records that key; long-press them to cancel / clear. Pressing OK with an empty box clears the mapping and drops the card to "Off".

| Action | Foreground app | System |
|--------|----------------|--------|
| Quick tap on Win | Receives configured key / combo (Win is replaced) | Dock does not open |
| Enabled Win shortcut (e.g. `Win+E`) | Depends on shortcut configuration | Shortcut takes priority over the mapping |
| Unhandled Win + key | Receives mapped target and the key | No corresponding shortcut |
| Long-press Win | Receives active mapped target held until release | Per the "Win long-press" table above |

If the mapped target has already been emitted, it is released before a priority shortcut; earlier key events cannot be undone.

For example, set it to `Esc` to make a Win tap act as `Esc`, or `Ctrl+C` to make it a copy shortcut. The mapped modifiers are injected as **real key events** in sequence, so continuous operations that require holding Ctrl (Ctrl+drag in a remote desktop) still work.

> 💡 **Relationship with ZUXOS 2.5 Remote Whitelist**: ZUXOS 2.5 provides a full-screen shortcut pass-through whitelist for select domestic remote desktop apps (ToDesk, UU Remote, Sunlogin). BetterZUIKey operates earlier in the system pipeline with broader coverage and allows remapping when clients cannot handle Win, without conflicting with the system whitelist.

**Special case: Ctrl + Enter**

Also uses independent options (not the standard five-mode table):

| Mode | Description |
|------|-------------|
| **Keep Default** | Pass-through; ZUI decides. When system switch is OFF, blocked in QQ to prevent accidental sends. |
| **Insert Newline** | Intercept Ctrl+Enter, commit `\n` via InputConnection (falls back to injecting plain Enter if IME inactive) |
| **Pass-through** | Always let Ctrl+Enter reach the foreground app without restrictions. |
| **Block** | Consume the event. Neither system nor app receives it. |

> ⚠ **Note**: "Insert Newline" requires enabling "Enter key sends message" in QQ's settings — QQ forcibly converts `\n` to send at the InputConnection level, which the module cannot bypass.

---

## 📱 App Templates

App templates allow per-app shortcut overrides. When the matched app is in the foreground, the template overrides take precedence over global settings. Unlisted shortcuts inherit global settings.

> 💡 If an app matches multiple templates, **the first** enabled template in the list wins.

### Example use cases:
- Passthrough Win+Tab in remote desktop apps so the remote host receives the window-switch command
- Block Ctrl+Shift+T in a browser so the browser receives the key and restores a tab

### How-To:

**Create a template**
1. Switch to the **Templates** tab
2. Tap **New Template**
3. Enter a name — duplicate names are auto-renamed

**Bind apps**
1. Tap **Select Apps** on the template card
2. Search and check target apps (multi-select)
3. Binding an app to multiple templates is not recommended — conflict warnings will appear
4. Tap **Done**

**Edit shortcut overrides**
1. Tap the template card to enter the editor
2. Each shortcut can be independently set:
   - **Switch**: enable or disable the shortcut
   - **Override mode**: Keep Default / Use ZUX / Use AOSP / Off / Block
   - **Inherit Global**: fall back to the global setting
3. Overridden keys are highlighted in blue — the editor also supports **search & filter**
4. Auto-saved on back

**Manage templates**
- Duplicate names get auto-suffix (-2, -3, …)
- Copy a template with optional app-list copy; first-match-wins applies
- Long-press drag to reorder

> ⚠️ Template changes take effect immediately when the target app comes to the foreground.

---

## ⚙️ Settings

### 🔌 Module Master Switch

Global on/off. OFF = all hooks disabled, ZUI default behavior for all shortcuts.

### ⌨️ Virtual Fn Key

Simulate Fn key functionality via software, mapping top-row keys to F1~F12.

> ⚠️ This module has compatibility issues with [KeyMapper](https://github.com/keymapperorg/KeyMapper/releases) in "Expert Mode". Expert Mode reads scan codes instead of keyCodes and cannot correctly map ZUI keyboard special keys (mute, split screen, etc.). Use the built-in Virtual Fn feature instead.

#### Trigger Modes:

**🔒 FnLock Mode**
- Press the FnLock toggle shortcut (default `` Win + ` ``, customizable or disableable in Virtual Fn settings) to toggle Fn lock
- When locked, single-press top-row keys output F1~F12
- The toggle shortcut is fully intercepted without leaking `Win` to apps
- Press again to unlock; disabling the toggle shortcut automatically resets FnLock to OFF

**⌨️ Temporary Fn Mode**
- When FnLock is OFF, hold `Win` + top-row key for temporary F1~F12
- When FnLock is ON, hold `Win` + top-row key for original function (volume, brightness, etc.)

#### Default Mapping (Lenovo Yoga Keyboard 17ef:6271)

| Top-Row Key | Fn Map | Top-Row Key | Fn Map |
|-------------|--------|-------------|--------|
| ESC | F1 | Brightness+ | F7 |
| Mute | F2 | Screenshot | F8 |
| Volume- | F3 | Maximize | F9 |
| Volume+ | F4 | Split Screen | F10 |
| Mic Mute | F5 | Star (Custom) | F11 |
| Brightness- | F6 | Delete | F12 |

#### ⚠️ System Modifier Key Remapping

Android's "Modifier Keys" remapping (Settings → Physical Keyboard → Modifier keys) allows swapping Caps Lock, Ctrl, Meta, Alt, and ESC.

The built-in default profile **maps ESC (keyCode 111) to F1**. If modifier key remapping is enabled (e.g. ESC → BACK), the default Fn profile will fail to match ESC, breaking virtual Fn.

**Solutions**:
- **Recommended**: Go to [Keyboard Detect](app://keyboarddetect), record a new profile under your current remapping state, then import and activate it
- Or: disable system modifier key remapping and use the built-in default profile

> 💡 Remapping state is in `/data/system/input-manager-state.xml`. The module matches by keyCode, so remapped keys no longer match profile entries.

#### Keyboard Profiles

Different keyboards have different scan codes. The module includes a default profile for Lenovo Yoga Keyboard (17ef:6271). For other keyboards, create or import a custom JSON profile.

**Setup:**
1. Go to [Virtual Fn Settings](app://fnsettings)
2. Select or import a matching keyboard profile
3. Manage profiles via [Profile Management](app://profilemanage)

See [Appendix B](#-appendix-b--creating-keyboard-profiles) for detailed instructions.

### 🎨 [Appearance](app://appearance)

- **Night Mode**: Auto (follow system), always on, always off
- **Material You Dynamic Color**: Extract theme color from wallpaper

### 📊 Log Level

Control LSPosed module log output verbosity:

| Level | Description |
|-------|-------------|
| SILENT | No log output |
| ERROR | Errors only |
| WARNING | Warnings and errors |
| INFO | Key events (startup, config changes, etc.) |
| DEBUG | Detailed debugging info |

> 💡 View logs via LSPosed Manager or logcat.

### 🔤 IME Enhancement

Go to Settings tab → "IME Enhancement". Bind a physical key combo for "Switch IME" and "Switch Language" respectively:

| Option | Description |
|--------|-------------|
| Follow System | No intervention, let ZUI handle |
| Ctrl+Shift | Modifiers pass through; fires on clean release |
| Ctrl+Space | Injects Ctrl+Space combo to IME |
| Alt+Shift | Modifiers pass through; fires on clean release |
| Right Alt | Standalone Alt_RIGHT key |
| Win Long-Press | IME switch when accepting text, voice assistant otherwise |
| Off | Block ZUI action, keys pass through |
| Ignore | Force consume, neither app nor system receives |

When accepting text, Win long-press prioritizes IME switching (500ms timer); otherwise voice assistant (2s timer).

#### Adaptation Strategies & Management

Under "IME Enhancement → IME Adaptation Management", you can configure the adaptation strategy for each detected input method:

| Strategy | How it works & Highlights | Use case |
|----------|---------------------------|----------|
| **Use System Framework** | Let the system IME framework manage language switching, **cycling in a custom rotation order by naming target subtypes** | IMEs with an installed [component module](#-component-modules) (which exposes languages as subtypes), or IMEs with native subtype support |
| **Remap Shortcut** | Intercept key presses and inject the IME's native language-switch shortcut (e.g. Shift or a specific combo) into the app | Universal fallback for regular IMEs without a dedicated component module |

**Language Rotation Order Setup**:
1. Check "Use System Framework" in Adaptation Management;
2. **Long-press** the IME entry to open the "Language Rotation Order" page, then drag to arrange your preferred sequence (the sequence is **saved independently per input method**);
3. To cycle through more than two languages, turn on "**Override default rotation order**" on that page (AOSP system framework defaults to cycling only between the 2 most recently used languages).

#### 🧩 Component Modules

Since v1.7.0, BZK no longer hooks IME processes directly. Adapting IME internals has been split into independent component modules so each can evolve at its own pace:

| Module | Target IME | Key Features |
|--------|------------|--------------|
| [Gboard Ext](https://github.com/CommandPrompt-Wang/BetterZUIKey-GboardExt) | Gboard | Internal language **exposed as subtype**, strict mode (language switching decided solely by framework), punctuation pipeline, quote/bracket auto-pairing, Enter does not commit in Chinese mode |
| [Lenovo OEM Sogou Ext](https://github.com/CommandPrompt-Wang/BetterZUIKey-SougouOEMExt) | Lenovo OEM Sogou IME | Subtype exposure, strict mode, punctuation pipeline, uppercase letters in Chinese mode, quote/bracket auto-pairing |
| [WeChat IME Ext](https://github.com/CommandPrompt-Wang/BetterZUIKey-WeTypeExt) | WeChat Input Method | Subtype exposure, strict mode, punctuation pipeline, quote/bracket auto-pairing |

---

## ⚠ Important Notes

1. This module is developed on **libxposed API 102** and requires an LSPosed framework supporting API 102. Please activate the module in LSPosed Manager and ensure the "**System Framework**" scope is enabled. Thanks to API 102 hot-reloading, subsequent module updates usually do not require restarting system_server.

2. System service compatibility paths cover Android 15–17 (SDK 35–37).

3. Modifying shortcut behavior may cause system issues or conflicts. Understand the effects before making changes.

4. Some shortcuts are ineffective on the lock screen or in certain scenarios — this is a ZUI system limitation, not a module issue.

5. If keyboard behavior becomes abnormal, turn off the module master switch, reboot, and troubleshoot step by step.

---

## 📦 Version

- **Version**: {{APP_NAME}} v{{VERSION}}
- **Project**: [GitHub](https://github.com/CommandPrompt-Wang/BetterZUIKey)

---

---

## Appendix A — Shortcut Reference

### Win + Letter

| Shortcut | Function | ZUI | AOSP |
|----------|----------|:---:|:----:|
| `Win + D` | Show desktop | | ✅ |
| `Win + S` | Global search | ✅ | |
| `Win + A` | Hide/show taskbar | ✅ | |
| `Win + Back` | Send ESC / Back | ✅ | |
| `Win + E` | Open file manager | ✅ | |
| `Win + I` | Open settings | | ✅ |
| `Win + L` | Lock screen | ✅ | |
| `Win + M` | Minimize window | | ✅ |
| `Win + N` | Notification panel | | ✅ |
| `Win + P` | Toggle PC mode | ✅ | |
| `Win + W` | Close foreground app (protects 5 system apps) | ✅ | |
| `Win + 1~8` | Open Dock app at position | ✅ | |
| `Win + Tab` | Recent tasks | ✅ | ✅ |

### Win + Arrow Keys

| Shortcut | Function | ZUI | AOSP |
|----------|----------|:---:|:----:|
| `Win + ↑ / Win + ↓` | Maximize / Restore window | | ✅ |
| `Win + ← / Win + →` | Split-screen left / right | ✅ | |

### Ctrl / Alt / Shift Combos

| Shortcut | Function | ZUI | AOSP |
|----------|----------|:---:|:----:|
| `Long-press Ctrl` | Show shortcut menu (requires toggle ON + Ctrl+/ = Keep Default) | ✅ | |
| `Ctrl + /` | Shortcut menu behavior mode | ✅ | |
| `Ctrl + Shift` | Binds to IME or language switching (see IME Enhancement) | ✅ | |
| `Ctrl + Space` | Binds to IME or language switching (see IME Enhancement) | ✅ | |
| `Ctrl + Shift + T` | Toggle touchpad | ✅ | |
| `Alt + Shift` | Binds to IME or language switching (see IME Enhancement) | ✅ | |
| `Ctrl + Enter` | 4 modes: Keep Default · Insert Newline · Pass-through · Block. Note: "Insert Newline" needs QQ Enter-to-send enabled. | ✅ | |
| `Alt + Tab` | Recent tasks switcher | ✅ | ✅ |

### ZUI Physical Keys (ZUI keyboard only)

| Key Code | Name | Function |
|----------|------|----------|
| 501 | Mute | Mute toggle |
| 502 | Touchpad | Touchpad toggle |
| 504 | Split Screen | Split-screen toggle |
| 505 | SuperConnect | Launch SuperConnect |
| 507 | Smart Key 1 | Custom shortcut (system Keyboard App Functions) |
| 508 | Smart Key 2 | Custom shortcut; not on all keyboards |
| 509 | Search | Global search |
| 510 | Settings | ⚠ Disabled when unlocked (ZUI Bug) |
| 511 | Fn Lock | Fn lock toggle + LED |
| 512 | Backlight | Keyboard backlight cycle |
| 514 | Touchpad Up | Open notification panel |
| 515 | Screen Lock | Lock screen |

> 💡 Except for 507 and 508, other ZUI physical keys and Print Screen **no longer** have module overrides on the Shortcuts tab — ZUI / the system handles them natively.

### Screenshot / Special Keys

| Key | Function |
|-----|----------|
| Print Screen (short) | Region screenshot |
| Print Screen (long) | Full-screen screenshot |
| Caps Lock | Show Toast + pass-through to app |
| Meta (short press) | Start menu (`overrideMetaSingle` controls override mode) |
| Meta (long press) | Voice assistant, etc.; module override available (incl. Run command…); IME switch if accepting text and bound in IME Enhancement |
| 520 Keyboard Restore | Disable physical keyboard |
| 521 Keyboard Flip | Enable physical keyboard + show on-screen keyboard |

### AOSP Accessibility Keys

| Shortcut | Function | Description |
|----------|----------|-------------|
| `Win + Alt + 3` | Bounce Keys | Ignore rapid repeated keystrokes |
| `Win + Alt + 4` | Mouse Keys | Control mouse pointer with keyboard |
| `Win + Alt + 5` | Sticky Keys | Press combo keys one at a time |
| `Win + Alt + 6` | Slow Keys | Require key to be held before registering |

> 💡 AOSP accessibility keys are controlled via `Settings.Secure`, synced with system accessibility settings.

---

## Appendix B — Creating Keyboard Profiles

Two approaches:

**Method 1: Semi-Automatic (Recommended)**

1. Go to [Virtual Fn](app://fnsettings) → [Keyboard Detect](app://keyboarddetect)
2. Press any key to auto-detect keyboard VID:PID
3. Press each of the 12 top-row keys, then tap "Fill" after each to assign the keyCode to the selected F-key slot
   - Auto-advances to the next F-key after filling
   - If you make a mistake, re-select the F-key and press the correct key to overwrite
4. Tap **Copy Config** to get the filled JSON template for direct import
   - Customize `name` and `friendlyName` fields as needed
   - Unfilled F-keys will retain a placeholder marker

**Method 2: Manual**

Write a JSON file in the following format and import via [Profile Management](app://profilemanage) → Import:

```json
{
  "profiles": {
    "<vendor:product>": {
      "name": "keyboard-name",
      "friendlyName": "Display Name",
      "keys": {
        "F1":  { "keyCode": <Android keyCode> },
        "F2":  { "keyCode": <Android keyCode> }
      }
    }
  }
}
```

**Example** (Lenovo XiaoXin Pad Pro GT keyboard, `17ef:6271`):

```json
{
  "profiles": {
    "17ef:6271": {
      "name": "Lenovo Keyboard Pack For Yoga Keyboard",
      "friendlyName": "Lenovo XiaoXin Pad Pro GT Keyboard",
      "keys": {
        "F1":  { "keyCode": 1 },
        "F2":  { "keyCode": 501 },
        "F3":  { "keyCode": 25 },
        "F4":  { "keyCode": 24 }
      }
    }
  }
}
```

**Field descriptions:**
- `<vendor:product>` — USB VID:PID in lowercase hex (model identifier, not serial)
- `keys` — F1~F12 physical key mappings using Android KeyEvent keyCode (not Linux key code)
- Fn trigger injects corresponding F-key (F1=131, F2=132, ..., F12=142)

> 💡 keyCode can be viewed in real-time on the Keyboard Detect page, or in LSPosed logs via `ALL KEYS keyCode=`.

---
