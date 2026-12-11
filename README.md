# ToolX
ToolX is a simple client-side utility mod for Vanilla Minecraft.

## Features
- **General:**
  - **Vanilla Video Settings:** Keep Minecraft's original Vanilla Video Settings screen active (`ON` by default), immediately restoring it even if other mods attempt to replace it
  - **Simple Mode:** Show only essential speedrunning options inside Vanilla Video Settings (`OFF` by default; `Display`: Max Framerate, Brightness, GUI Scale; `Quality & Performance`: Render Distance, Simulation Distance, Entity Distance, Particles) while keeping hidden options functional; locked while `Vanilla Video Settings` is `OFF`
  - **F3 + F:** Cycle render distance on the fly (`F3 + F` to increase, `F3 + Shift + F` to decrease) **(removed in 1.19+)**
  - **Clean F3:** Align left/right F3 debug lines cleanly flush against screen edges without background boxes or section headers, hide the F3 `Debug charts:` hint lines, and make the Pie Chart background transparent (`ON` by default)
  - **Auto Settings:** Configure standardized sections in `General` (`Use Auto Settings`, `Reset to Default`, `FOV`, `Closed Captions`, `Perspective`, `Sprint Toggled`), `Video Settings` (synced automatically with the 7 `Simple Mode` options), and `F3` (`Hitboxes`, `Chunk Borders`, `Pie Directory`) with `config/toolx_auto_settings.json` live reload and accidental-reset cache restore
  - **Thin Mode:** Toggleable Thin Mode (`340:1080` center strip, `~300ms` synced strip transition, narrows frustum culling, automatically opens Vanilla `F3` Debug Overlay on entry if closed and restores it back to closed on exit, keeps Vanilla Chat—both live history and typing input bar/suggestions, scaled consistently with unprojected hover/click coordinates and lifted cleanly above the hotbar—Closed Captions, Effects, Scoreboard, Actionbar, Title, BossBar, Tab List, Saving Indicator, and offhand-stable Hotbar inside the center strip with uniformly balanced HUD text scaling, hides the `F3 + Esc` `"Game Paused"` label, smoothly transitions and confines clipped F3 debug groups as well as secondary F3 charts (`F3 + 2` FPS/TPS, `F3 + 3` Bandwidth/Ping, `F3 + 4` Lightmap) inside the strip, keeps independently draggable tight-fitted `C:` (sourced from F3 `Chunk Sections` for both Vanilla and modded chunk renderers) & `E:` counters on the left and symmetrical color-matched `entities` & `blockEntities` percentage boxes locked to `root.frame.extract.level` on the right synchronized with Vanilla `F3` Debug Overlay open/close/refresh, and fits the Vanilla 3D Pie Chart & legend directly inside the center strip above the hotbar when `F3 + 1` is open)
- **Pie Chart:**
  - **Auto Reset:** Reset pie chart profiler data automatically when entering a new chunk (`ON` by default)
  - **Better Navigation:** Hold `Ctrl` + type digits (`10`, `11`, `57`, etc.) to navigate Pie Chart entries beyond `9`, auto-jumping immediately once no longer-prefix match is possible (or on releasing `Ctrl`), while preventing accidental hotbar slot swaps (`ON` by default)
- **Key Binds:**
  - **Traverse Back:** Remappable key/mouse bind for stepping up `[0]` in the Pie Chart (defaults to `0`)
  - **Backspace:** Remappable key/mouse bind for triggering `Backspace` in focused text fields/screens such as Recipe Book search and Chat (defaults to `Backspace`; temporarily suppresses the Windows Start key only while the Recipe Book is visibly open when bound to `Win`)

## Configuration
ToolX can be configured in-game via **Options** ➡ **Credits & Attribution** ➡ **ToolX**
