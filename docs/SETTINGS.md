# PlayerDex settings

The defaults below apply to a fresh profile. Minecraft keeps existing key mappings, and PlayerDex keeps compatible values in `config/playerdex/dex.json`.

| Setting | Where | Default | Effect | Level |
| --- | --- | --- | --- | --- |
| Open Book | Book Settings or Minecraft Key Binds | J | Open the Dex | Basic |
| Toggle camera | Book Settings or Minecraft Key Binds | Y | Raise or lower the camera | Basic |
| Take photo | Key Binds or camera | Enter or left click in camera | Capture the current aperture | Basic |
| Zoom in / out | Key Binds or camera | Unbound. Mouse wheel works in camera mode | Adjust built-in zoom | Basic |
| Camera cursor | Book Settings or Minecraft Key Binds | Right Shift | Hold to use viewfinder buttons | Basic |
| Other camera actions and Pause tracking | Minecraft Key Binds | Unbound | Optional shortcuts | Advanced |
| UI effects | Book Settings → Display | On | Page and camera animations and their local sounds | Basic |
| Photo display quality | Book Settings → Display | Original | Viewer resolution cap | Basic |
| Camera shortcut | Book Settings → Display | Auto | Pocket when it fits, otherwise Mini | Basic |
| High contrast rarity | Book Settings → Display | Off | Higher contrast rarity badge and tag labels | Basic |
| Fetch missing skins now | Book Settings → Data and privacy | Manual action | Start one background Mojang skin fetch | Basic |
| Auto-fetch missing skins | Book Settings → Data and privacy | Off | Fetch missing skins after consent | Advanced |
| Tracking scope | Book Settings → Tracking | Hypixel only | Choose Hypixel, all servers and local worlds, or off | Basic |
| Pause tracking | Book Settings → Tracking, or optional key | Off | Temporarily stop recording and prevent captures | Basic |
| Notifications | Book Settings → General | On | First-encounter and achievement toasts | Basic |
| Welcome | Book Settings → General | Opens on first Book use | Reopen the welcome spread with current keybinds | Basic |
| Global photo storage | Data | 1 GiB | Reject new captures above the selected cap | Advanced |
| Format | Camera Menu → Photo | Wide 16:9 | Aperture aspect ratio | Basic |
| Capture quality | Camera Menu → Photo | Medium | Maximum scene resolution when saving | Basic |
| Film look | Camera Menu → Photo | Natural | Develop new photos as Warm, Faded, or Black and white | Basic |
| Self-timer | Camera Menu → Photo | Off | Wait 3 or 10 seconds before the photo | Basic |
| Flash | Camera Menu → Photo | On | Brief white flash after capture | Basic |
| Shutter sound | Camera Menu → Photo | On | Local camera feedback sounds when effects are on | Basic |
| Camera style | Camera Menu → Camera | Full body | Choose Full body, Compact or Minimal | Basic |
| Thirds grid | Camera Menu → Camera | Off | Show a framing guide | Basic |
| Compact window size | Camera Menu → Camera in Compact | Medium | Target aperture height | Basic |
| Hide nametags | Camera Menu → Scene | Off | Hide selected nametags during camera mode | Advanced |
| Selfie | F5 in the camera, or live Camera Menu → Scene | Off on entry | Temporarily use vanilla front-facing third person | Basic |
| PlayerDex zoom | Camera Menu → Scene | On unless a known zoom mod is installed | Enable camera-only zoom, wheel and zoom keys | Basic |
| Markers | Camera Menu → Subjects | Brackets | Change the guide style for eligible subjects | Advanced |
| Main marker only | Camera Menu → Subjects | Off | Show only the main subject's guide | Advanced |
| Freeze frame | Camera Menu → More | On | Briefly show the captured frame | Advanced |
| Develop preview | Camera Menu → More | On | Show the developing print after a shot | Advanced |
| Max subjects | Camera Menu → Subjects | 3 | Limit credited subjects per photo | Advanced |
| Other marker names | Camera Menu → Subjects | Off | Show names of other credited subjects where they fit | Advanced |
| Minimum subject size | Camera Menu → Subjects | 6% | Minimum visible height for a marker and photo credit | Advanced |
| Max zoom | Camera Menu → More | 4× | Limit camera zoom | Advanced |
| Slower aim when zoomed | Camera Menu → More | On | Slow mouse turns while using built-in zoom | Advanced |
| Camera UI scale | Camera Menu → More | Auto | Adjust camera UI size and Camera Menu text | Advanced |
| Viewfinder dimming | Camera Menu → More | Off | Shade the scene outside Compact or Minimal | Advanced |
| Camera enabled | Camera Menu → More | On | Disable camera rendering if a renderer conflicts | Advanced |
| Card frame and backdrop | Profile | Leather and Paper | Change the local card appearance | Basic |
| Motto and featured print | Profile | Empty | Fill in a short title and choose a local photo | Basic |
| Photo distance | Camera Menu → Subjects | 48 blocks | Maximum range for photo credit | Advanced |
| Back up or restore | Data | Manual action | Save everything to one file, or replace the Dex with a saved file | Basic |
| Photos per player | Data | 20 | Remove the oldest link if a gallery exceeds this limit. Lowering it asks first | Advanced |
| Saved message | Camera Menu → More | On | Show capture confirmation | Advanced |
| Achievement toasts | Book Settings → General | On | Allow achievement toasts when Notifications is on | Advanced |
| Note length limit | JSON `collection.noteMaxLength` | 200 characters | Cap new note edits | Advanced |

The audit retained the player-facing defaults. Capture quality later moved from
Low to Medium, and photo distance from 24 to 48 blocks. Saved choices are kept. The Hypixel scope, opt-in skin
fetch, visible nametags, enabled encounter notifications, and Auto shortcut
all match a clean install. The retired first-world tips options are ignored
when older saves load. Other saved options continue to migrate.

The fresh-profile test starts before any Dex file exists. It checks the
settings above, the default Profile card, and the opt-in Mojang skin fetch.
Minecraft stores keybinds separately. Reset a binding in Settings to get its
current default.
