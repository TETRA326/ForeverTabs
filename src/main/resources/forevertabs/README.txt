FOREVER TABS
============
Files in this folder:
  tabs.json      Everything: tab order, our tabs and their sections (banners), what goes in each, which old tabs hide.
  state.json     Which headers you collapsed (saved automatically).
  dump.txt       Written on each build. Every creative tab with its id, item ids, and whether it was hidden.
  banners/       Custom banner art. A file named <section id>.png replaces that section's banner.
                 _TEMPLATE.png and _TEMPLATE_GUIDE.png show the size and label zone.

In game:
  Click a header to collapse/expand it. Shift+click collapses all (or expands all if all are collapsed).
  The icon column left of the inventory jumps to a header (max "jump_bar_rows" per column).
  Right-click a jump icon while holding an item to make it that header's icon; empty-handed resets it.
  The small arrows button right of the creative inventory (or /forevertabs order) opens the tab-order screen.
  /forevertabs reload  re-reads tabs.json and banners (adding/removing/renaming whole TABS needs a restart).

Tab order:
  "tab_order" lists tab ids (see dump.txt) in the order you want. Tabs not listed go after, in their
  original order ("sort_rest": "original") or A-Z ("sort_rest": "alphabetical").
  The tab-order screen writes this list for you (old tabs.json is kept as tabs.json.bak).

Item matchers (used in "include", "exclude", "ignore_items", "leftover_assign"):
  create:shaft          one item
  create:*_valve_handle wildcard (* = anything)
  @railways             every item from a mod
  #c:seeds              an item tag
  tab:create:palettes   every item in that original creative tab, in that tab's order
An item can be listed in several sections and tabs.

Section options:
  "icon": "create:cogwheel"   jump-bar icon (default: first item)
  "banner": {"type":"basic","color":"#RRGGBB"}
            {"type":"sprite","sprite":"aeronautics:banner"}
            {"type":"texture","texture":"ns:textures/...png","width":162,"height":18,"frames":1,"frame_ms":100}
            {"type":"none"}   no header row at all
  "label": false      hide the title plate
  "skip_placed": true skip items an earlier section already used
  "auto_leftovers": true  one section per hidden tab, with everything not placed elsewhere

Tab options: "process_priority" (lower fills first; Create: Other is last so it only gets true leftovers),
"counts_as_placed": false (items here can still appear in leftovers; used by Favorites).
"leftover_assign": {"matcher": "tab id"} moves leftover items under another tab's header in Create: Other.
To show an old tab again, add its id to "keep_tabs". Remove the mod jar to undo everything.
