# LumiView

Paper **26.3**, Java **25**. Container previews on vanilla shelves, tabletop decorations, private building tools and inspection hints. No resource pack or client mod.

## Install

LumiView requires **PacketEvents** on the server. The build uses PacketEvents **2.14.0** for Spigot/Paper. Install it separately, even if you plan to disable holograms.

1. Build LumiView with Java 25 using `./gradlew build` (Windows users can run `gradlew.bat build`).
2. Stop the Paper server. If upgrading from ShelfView, remove its old JAR so both plugins do not run together.
3. Place the PacketEvents Spigot/Paper JAR and `build/libs/LumiView-1.0.0.jar` in the server's `plugins/` folder.
4. Start the server and check the console for both plugins. LumiView discovers existing shelf links automatically.

If Paper reports a missing `packetevents` dependency, check that the PacketEvents server plugin is installed and loaded successfully. The LumiView JAR does not bundle it.

## First things to try

Start in Survival with spare items. Run **`/lumiview`** for the clickable guide. When a tip says **press sneak**, aim first, then tap the sneak key without clicking. Release it between readings.

1. **Find supplies.** Place an empty shelf against the side of a barrel containing an oak log. Hold another oak log, put a compass in your offhand and sneak facing the shelf. The matching slot sparkles just for you.
2. **Decorate a counter.** Sneak-right-click the top of a stone block with a diamond, then with an emerald. With a brush in your main hand and an empty offhand, sneak-right-click a gem to swap the pair. Punch a piece to retrieve it.
3. **Measure a wall.** Hold string and press sneak at opposite corners within 30 seconds. Both end blocks count. Try it again with glowstone dust in your offhand to find the center.
4. **Compare a meal.** Place bread and a golden carrot together on another solid surface. Aim at either dish with paper in your main hand and press sneak. The private menu shows one serving of each.

| I want to… | Start here |
| --- | --- |
| Find a control or hide an effect | [Guide](#in-game-guide) · [Personal visibility](#personal-visibility) · [Placement settings](#placement-settings) |
| Organize storage | [Shelves](#shelves) · [Shopping lists](#search-with-a-shopping-list) · [Packed boxes](#check-a-packed-box-or-bundle) |
| Decorate a room | [Placement](#placement-settings) · [Rearranging](#rearrange-a-group) · [Books](#placeable-books) · [Bottles](#placeable-bottles) · [Plants](#tabletop-plants) · [Artifacts](#tabletop-artifacts) · [Arrows](#tabletop-arrows) · [Dyes](#tabletop-dye-palettes) · [Lanterns](#tabletop-lanterns) |
| Plan a build | [Measuring](#measure-a-build) · [Materials](#miniature-building-samples) · [Beacons](#plan-a-beacon) · [Conduits](#build-a-conduit-frame) · [Lighting](#check-the-lighting) · [Redstone](#redstone-controls) |
| Lay out a route | [Stairs](#plan-stairs) · [Tracks](#plan-a-minecart-track) · [Wiring](#plan-a-redstone-wire) · [Recall a plan](#recall-a-measurement) |
| Explore | [Fireworks](#check-a-rocket-before-flight) · [Bows and crossbows](#check-a-crossbow) · [Arrow supplies](#plan-arrow-supplies) · [Tipped arrows](#preview-tipped-arrows) · [Targets](#target-practice) · [Tridents](#check-a-trident) · [Map walls](#plan-a-map-wall) · [Waypoints](#keep-a-waypoint-book) · [Portals](#plan-a-nether-portal) · [Moon calendar](#pocket-moon-calendar) · [Weather](#weather-clock) |
| Work together | [Rock, paper, shears](#rock-paper-shears) · [Request supplies](#show-an-item-to-another-player) · [Share a measurement](#share-a-measurement) · [Share a marker](#spyglass-markers) · [Compass readings](#compass-readings) |
| Tend a farm | [Irrigation](#plan-irrigation) · [Crops](#checking-crops-and-eggs) · [Animals](#checking-animals) · [Harvests](#harvest-totals) |
| Check a workstation | [Recipes](#take-crafting-notes) · [Cooking](#cooking-and-brewing-timers) · [Templates](#copy-a-smithing-template) · [Enchanting](#check-an-enchanting-room) · [Anvils](#anvil-repair-estimates) · [Grindstones](#grindstone-repair-estimates) · [Mending](#plan-a-mending-repair) |
| Test a server | [Build and playtest checks](#verification) · [Inventory privacy](#inventory-activity-settings) · [Limits](#behavior-and-limits) |

## In-game guide

**`/lv` is short for `/lumiview`.** Both names support the same commands and permissions. Use the full name if another plugin already handles `/lv`.

Type **`/lumiview`** to open the clickable guide. Choose a topic in chat or type `/lumiview help` followed by a space and press Tab. Try `/lumiview help place` for decorating, `/lumiview help farm` for crops and animals, or `/lumiview help workshop` for timers, repairs and redstone. The guide follows server settings. Browsing topics leaves your preferences unchanged.

Long topics show three tips at a time. Click **Next**, **Prev** or **All**. You can also jump to a page with **`/lumiview help place 2`** or see the full list with **`/lumiview help place all`**. Tab after a topic to see the available pages.

**Look up an item before crafting it.** Choose **By item** and click **Look up**, or type `/lv help item clock`. Press Tab to complete an item ID. Spaces, underscores and the `minecraft:` prefix work. Try `/lv help item water bucket` or `/lv help item string all`.

This lists enabled controls for a standard item in either hand. For controls that depend on damage, enchantments or a particular pair of items, check what you’re actually holding.

Choose **In hand** or run **`/lumiview help held`** to find controls for your current main-hand item. Switch items and click **Refresh** to try another. A clock shows both animal and cooking checks. An empty hand shows pickup and inspection controls. Looking up an item never presents it to other players.

Choose **Offhand** or run **`/lumiview help offhand`** to find controls for your offhand item. Try paper for packing lists and reverse controls, a stick for miniature displays, or string for measuring through a spyglass. You can also check which items work in either hand. Switch items and click **Refresh**. The guide reads only the selected hand.

Choose **Both hands** or run **`/lumiview help hands`** to check what the two items you’re holding can do together. Try string with a spectral arrow for a connected border, or a clock with a bowl to check pet food. If only the reverse order works, the guide suggests swapping hands. Click **Refresh** after changing items. Looking up a pair never moves your items or performs the action.

Choose **Find** and click **Search**, or try **`/lumiview help find water bucket`**. Search checks the enabled instructions for all your words in any order. Spaces, hyphens and underscores work alike. You get one example per matching topic. Click its topic to open the page containing that tip. Numbered buttons beside it open other matching pages. Try **`/lv help find horse`** and hover over each button to preview the matching tips.

Search for **`inventory privacy`** or **`hide animations`** to open Settings without changing a preference.

**Press Tab after two letters** to complete a search word. Try `/lv help find allay du` for `duplication` or `/lv help find water_bu` for `water_bucket`. Suggestions come from enabled tips that also match your earlier words.

Choose **Looking at** or run **`/lumiview help here`** while aiming within six blocks. Try a copper bulb, a shelf, a crop or a wolf. Aim at something else and click **Refresh**. Try a single bottle, then add a second bottle to see the brush and group pickup controls. The guide suggests controls without checking a container’s contents, inspecting equipment or starting an interaction.

**Choose Match** on that page or run **`/lv help match`** to narrow the tips to the target and your two held items. Aim at a cow with a clock and offhand bowl. Switch to an amethyst shard, aim at an allay and click **Refresh**. Choose **All tools** to see other controls for that target. The guide only suggests actions. Ownership, permissions and the current state of the target still apply.

**Find tools already on your hotbar.** Aim at a target and choose **Hotbar** or run `/lv help hotbar`. Each tip lists the slots that work with your current offhand. Aim at a brewing stand with nether wart in your offhand and a clock and water bottles on your hotbar. Switch the nether wart for paper and click **Refresh**. The clock now offers a batch check. Empty and concealed slots are skipped. Nothing moves or activates.

## Shelves

1. Place a container and put items inside.
2. Place an **empty shelf directly against the container**, at the same height, facing away from it. Sneak while placing to avoid opening the container. Chests require the shelf to face the same direction as the chest; other containers allow shelves on any horizontal side.
3. The shelf shows the first three unique items, refreshing every half second. Repeated stacks appear only once, with one item per display slot. Items with different names, enchantments, or other metadata remain distinct.
4. Place two adjacent, matching-facing empty shelves across the front of a double chest to display up to six unique items: three on each shelf, without repeats between them. With only one eligible shelf, it shows the first three items from the combined chest inventory.
5. Right-click a shelf to open the linked container, including while sneaking.

Supported blocks include chests, trapped chests, barrels, furnaces, blast furnaces, smokers, hoppers, dispensers, droppers, brewing stands, shulker boxes, and crafters. Support uses Bukkit's block `Container` interface. Ender chests and other shelves are excluded.

All wood variants work. Shelves without a supported container, or shelves already holding real items, keep their normal behavior. Remove any stored shelf items before using a shelf as a preview. Breaking either block removes the preview; stored items remain in the container. No commands or registration are needed, and existing shelves are discovered when their chunks load.

For a shulker box, keep the half block immediately beyond the lid clear. An upward-facing box can open under a top slab. A bottom slab in the same space blocks it.

### Find a matching shelf

Put a **compass in your offhand**, hold the item you’re looking for in your main hand, and sneak. Green sparkles appear at matching preview slots just for you. Swap the item or release sneak to change or stop the search. Stack size can differ, but names, enchantments and other metadata must match.

For **directions in private chat**, hold a sample or shopping list and run `/lumiview locate`. You’ll get the material, left/middle/right slot, direction, distance and height of the closest visible match. Use `/lumiview locate missing` to skip shopping list entries you already have. Both commands work without a compass or sneaking.

**Restock a tabletop arrangement.** Empty your main hand, aim at a group of building samples, plants, lanterns, artifacts, arrows, dyes or treasures within six blocks and run `/lumiview locate missing`. You’ll see how many of each piece you still need for one set and the nearest visible shelf slot for each exact match. The count includes your offhand. A renamed piece needs the same name and item details. Groups with hidden names or tooltips stay private.

Click **Copy set** to copy the base materials for the whole arrangement. If you have part of the set, **Copy missing** copies just the shortfall. Paste into a book and quill for a shopping list. Directions still distinguish renamed or decorated pieces. The clipboard combines them by material and leaves out names and other details.

For a visual check, keep your main hand empty, hold a **recovery compass in your offhand** and sneak while aiming at the arrangement. Shelf previews of missing pieces sparkle just for you. Collect enough of a piece and its sparkles stop. Look away to end the search.

**Search empty-handed** with `/lumiview locate find oak log`. This shows up to three visible slots, closest first. Use part of an English material ID or a custom name. Spaces and underscores match, and capitalization doesn’t matter. Try `/lumiview locate find backup pick` to find a named tool. Only you receive the directions.

The finder checks the twelve nearest matching slots within twelve blocks, on the front of linked shelves. It skips obstructions, items with hidden tooltips, and everything outside the current preview page. Use `/lumiview hide hover` to hide the sparkles and disable directions for yourself or set `shelf-finder: false` to disable the feature server-wide.

### Search with a shopping list

Without a sample, write the following on page one of a **book and quill**. Press Enter between lines and click **Done** to keep the book editable.

```text
?iron
?oak log
?backup pick
```

**Continue on another page.** End a page of shopping entries with `+page` on its own line. For example, put `?64x =stone` and then `+page` on page one. Put `?16x =torch` on page two. Your searches, progress checks and `/lv present list` drafts now include both. Remove the marker to go back to the first page.

Each page needs at least one valid search and the marker must be its last nonblank line. The finder stops after 12 distinct entries or 12 pages. The first quantity for a repeated entry wins. **Sharing with a helper always stops at page one.**

**Paste longer lists one page at a time.** When a list may wrap past the bottom of a book page, you’ll see **P1**, **P2** and so on next to the full copy button. Click **P1**, paste into the first blank page, then click **P2** and paste into the next. Each section already includes `+page` when another follows. The original button still copies everything at once. The page estimate assumes standard character widths. Custom fonts can change where text wraps.

If you use text filtering and the book has a filtered page, shelf searches, shopping lists and packing checks all use that version.

Hold the book in your main hand, put a compass in your offhand and sneak. Every visible match can sparkle, including several on the same shelf. The first twelve distinct `?` lines match any part of an English material ID or custom name. Capitalization doesn't matter and underscores count as spaces. For example, `?iron` matches both iron ingots and iron axes.

Edit the list to change your search. Ordinary notes are ignored. With no search lines or with a signed book, the finder looks for an exact copy as usual. Your list stays private. The finder reads only current shelf previews and never opens a container or reads books on a shelf.

**Shop one row at a time.** Hold your book and quill and run `/lv locate list`. Check the loose items you have, then click **Shelf** on any row for up to three nearby matching slots. Click **List** to recheck progress after collecting supplies. You can also use `/lv locate list 2` to inspect the second entry directly.

**Look inside carried storage.** With activity hints and carried storage enabled, click **Packed** on the same menu or use `/lv locate list 2 packed`. The largest matches appear first, including a box or bundle in your offhand. For a quantity like `?64x =oak_log`, you’ll see loose items, packed items and how many more you need. Loose counts skip the list itself and anything in the offhand.

Buttons identify the entry by row number alone. Each click reads the list you hold at that moment, including your text filtering settings. Reopen the menu after editing or swapping books. A row number refers to the order of distinct searches across all included pages.

**Swap the offhand compass for paper** to check your progress. Aim at a surface within six blocks and press sneak with the book and quill still in your main hand. A private checklist shows each phrase in page order for five seconds. Green counts show what you carry. Red zeros mark missing items. **On hand · 2/3** means two of the three phrases matched.

**Add a quantity** with `?64x oak log` or `?16× iron ingot`. Leave a space after the x. With 32 logs, the checklist shows **32/64** in yellow. Missing items are red. Green means you have enough. **Ready** counts completed lines. A line without a quantity needs just one match. The first occurrence of a phrase sets its goal. Shelf and box searches still show matching items in any quantity.

**Count one material exactly.** Write `?64x =stone` to count stone, excluding cobblestone, redstone and other items named “Stone”. A renamed stone block still counts. `?=oak_log` and `?minecraft:oak_log` are equivalent. A plain `?oak log` still finds dark oak logs too.

Lists copied from LumiView use `=` automatically. For example, powered rails won’t satisfy a request for the regular rail at a corner. Older lists keep their original partial matching. Add `=` before an item ID to make an older line exact.

Try `/lv locate find =stone` for shelves or `/lv locate packed =stone` for carried containers. Use the full English item ID after the equals sign.

**Put a recovery compass in your offhand** and sneak with your shopping list to find only what’s missing. For `?64x =oak_log`, oak logs sparkle while you carry 63 and stop at 64. Spend a log and the sparkles return. An ordinary compass still finds all matches. Both searches use `shelf-finder`.

Each phrase counts independently. For example, one iron pickaxe counts once under `?iron` and once under `?pick`. The checklist counts visible items in your storage slots and hotbar. It skips the list itself, armor and your offhand. The paper check and missing-item searches leave packed contents out.

**Put a regular chest in your offhand** to include visible items inside all your carried shulker boxes and bundles. Hold the list, aim at a surface and press sneak. With 12 stone loose, 40 in a box and 12 in a bundle, `?64x stone` turns green under **On hand + packed**. Containers inside other containers count as items and stay closed. Locked boxes, unresolved loot and concealed contents stay out of the totals.

Both checklist gestures use `world-displays` and `carried-storage` and work even with shelves disabled.

### Rotating shelf previews

Set `shelf-page-seconds: 5` in `plugins/LumiView/config.yml` and restart to rotate through the unique items every five seconds. A single shelf advances three items at a time. Two linked shelves on a double chest advance together by six. The last page leaves unused slots empty, then wraps to the first page. Hover tooltips and optional stock totals follow the current page.

Rotation is off by default (`0`). **Anyone who can see the shelf can see every page.** Only enable it for storage you want to display publicly. Zero or negative values keep the first page visible.

Hover labels follow the preview sent to you. When a hopper rearranges storage, the label stays with the pictured item until the next shelf update. Locking the container suppresses its tooltip immediately.

## Check a packed box or bundle

**Find room for a stack.** Hold an item and run `/lv locate room`. The private list shows space for that exact item in your carried shulker boxes and bundles. The closest whole-stack fit comes first in green. Yellow entries can take part of the stack. The total includes containers beyond the five shown. Named or modified stacks only merge when their details match.

Empty shulker slots count too. Bundles use each item's stack limit, so a bundle with eight ender pearls can still take 32 ordinary blocks. Concealed items, locked containers and unresolved loot are skipped. Use a sample other than a box or bundle. The estimate skips bundles with nested bundles or special bee contents. No items move.

**Find which container to open** with `/lv locate packed oak log`. This searches the visible contents of carried shulker boxes and bundles for a material or custom name. For an exact match, hold a sample and run `/lv locate packed` without words. Hold a shopping list instead to find items matching any line. Overlapping phrases count the same stack once.

The private chat result shows the total packed and the five slots holding the most matches. It checks the hotbar, the three rows above it and your offhand. Count rows from the top and slots from the left. Loose items stay out of the total. You can use this with shelf previews disabled.

Hold a **shulker box or bundle in your main hand and paper in your offhand**. Aim at a surface within six blocks and press sneak. A five-second packing list appears just for you. The container stays in your hand.

Matching stacks add up even when they're in different slots. Named variants stay separate. The list shows the first five distinct items, then how many more kinds are inside. Nested containers count as items. An empty box or bundle shows **Empty**.

To **search several boxes**, put your [shopping list](#search-with-a-shopping-list) in your offhand in place of paper. Switch between boxes or bundles in your hotbar and press sneak each time. The search checks every slot before choosing five matches to show. A box without a match shows **No matches**.

If the list includes a quantity such as `?64x stone`, you get a **Packed** checklist for that box or bundle. It includes every requested line, even for missing items. Each check counts only that container’s visible contents. Switch boxes to compare them without mixing their totals.

Locked boxes, unresolved loot tables, concealed contents and items with hidden names or tooltips are skipped. Packing lists use filtered book titles when available. This requires `world-displays` and `carried-storage`. Use `/lumiview hide activity` to turn off personal readings.

## Placement settings

With `placed-items: true`, you can turn off new placements and additions by setting `place-books`, `place-bottles`, `place-foods`, `place-treasures`, `place-samples`, `place-plants`, `place-lanterns`, `place-discs`, `place-artifacts`, `place-arrows`, `place-dyes` or `place-tools` to `false` in `plugins/LumiView/config.yml`. All default to `true`. Restart after editing. A disabled category leaves normal block interactions available. Existing items remain visible and can still be retrieved with an empty hand or a punch.

For books, food, treasures and bottles, right-click an existing display with the item in either hand to add to it. Sneak for food, treasures and bottles. When both hands offer a placement, the main hand takes priority.

If a plugin blocks the display entities, LumiView removes the incomplete model and keeps the items saved. It retries the model after ten seconds or when the chunk reloads. Removing the support still triggers normal item recovery during the wait.

### Compact models for busy rooms

Set `compact-models: true` and restart to simplify books and bottles. A four-book pile uses **29 entities instead of 117**, including its one pickup target. Four filled potions use **28 instead of 76**, including all four targets. These counts describe the models. The effect on frame rate and server load depends on the room and the number of viewers.

Books keep their colored covers, pages and spine, with less ornamentation. Bottles keep their liquid colors and use simpler glass shapes. Empty bottles retain an open neck. Pickup areas, stacking, saved items and other display types stay the same. Set it back to `false` and restart to restore full detail.

## Rearrange a group

**Pack a display for travel.** In Survival, hold an empty bundle with leather in your offhand. Sneak-punch a group of building samples, plants, lanterns, artifacts, arrows, dyes or treasures. Every piece moves into the bundle in display order, even with a full inventory. Keep the leather. Colored and renamed bundles work too.

The entire set must fit. For example, one banner pattern needs a bundle to itself. An occupied bundle, a hidden piece, a disabled category or a denied removal leaves the display in place. Set `bundle-displays: false` to disable the gesture.

**Unpack at the new spot.** Keep the filled bundle in your main hand and leather in your offhand. Sneak-right-click a solid top with space above it. The display uses the bundle's current order and your new facing. You keep the empty bundle and leather.

You can also fill a bundle yourself with one to four pieces of a single supported kind. Two emeralds in one stack take two places. The whole group must pass the placement checks. While using this combination, sneak-right-clicks on blocks or air reserve the bundle for unpacking. Put the leather away to empty the bundle normally.

**Put paper in your offhand to reverse an edit.** Sneak-right-click with a stick to turn the other way, a feather to bring the bottom book to the top, or a brush to swap counterclockwise. To undo a brush swap, aim at the piece you moved in its new spot. The paper stays in your hand. Empty your offhand to go forward again.

**Swap two pieces you choose.** Hold a brush in your main hand and string in your offhand. Sneak-right-click one piece, then another on the same display within 15 seconds. Try opposite corners of a four-piece arrangement. Click the first piece twice to cancel. Only you see the selection. Changes to the display cancel it, and books still use a feather.

**Replace one piece** by holding an item of the same category in your main hand and a brush in your offhand. Sneak-right-click the piece to exchange it. Try changing one flower in a full garden, swapping a bottle for a potion or replacing the top book. The other pieces and the display’s orientation stay put.

In Survival only one replacement is used. The old piece joins a matching stack or goes into an empty storage slot. If there’s no room, you’ll see a hint and nothing changes. **Hold just one replacement** to put the old piece directly into the selected slot, even with a full inventory. In Creative your hand stays the same. Both removal and placement must be allowed. A different category or an identical item leaves the display alone.

**Pull a display one block** with a lead in your main hand and an empty offhand. Face the display straight on and sneak-right-click it. The group slides one block opposite the direction you face. Its contents, order and orientation stay together. The lead stays in your hand.

**Push a display one block** by using a regular or sticky piston in place of the lead. Sneak-right-click with your offhand empty to move the group in the direction you face. The piston stays in your hand.

**Move one piece with a hopper in your offhand.** Sneak-right-click with a lead to pull or a piston to push the targeted piece. A new display keeps the original orientation. Move the piece into a matching group with room to add it at the end, keeping that group’s orientation. Books move from the top of one pile to the top of the next. Both tools stay in your hands.

**Trade places with a slimeball in your offhand.** Sneak-right-click a display with a lead to swap it with the group one block toward you. Use a piston to swap with the group one block farther away. Try exchanging a book pile and a set of flowers on a full counter. Each keeps its contents, order and facing. An empty spot leaves the display in place.

**Trade just one pair with an iron chain in your offhand.** Line up two displays of the same kind and size. Sneak-right-click one piece with a lead to exchange it with the matching slot one block toward you, or use a piston to reach one block farther away. Try the same corner of two four-flower gardens. Each display keeps its facing and every other piece stays put. Book piles can be different heights and always trade their top books.

**Choose both slots across tables.** Keep the iron chain in your offhand and switch to a brush. Sneak-right-click a piece on one display, then a piece on another within 15 seconds. Both displays must be visible, within six blocks and of the same kind. They can have different sizes and facings. Try swapping a single poppy with the back corner of a four-flower garden. Click the same display again to cancel. Both sites must allow removal and placement.

Keep both positions within six blocks. The new spot needs a solid top at the same height and room for the items. When your offhand is empty, the destination must also be empty. Each removal and placement must pass protection checks, and both categories must allow placement. A denied move leaves both spots unchanged.

**Repeat an arrangement with a crafting table in your offhand.** Sneak-right-click a group of building samples, plants, lanterns, artifacts, arrows, dyes or treasures with a lead to build a second group one block toward you. Use a piston to build one block away. The original stays put, and the second group keeps its order and facing.

Carry one complete set in your hotbar or inventory, including matching names and other item details. Aim at the original and press sneak with paper in your main hand to count sets first. Survival spends one set only after every piece passes placement checks and the new group saves. Creative requires the set and keeps it. Both tools stay in your hands. Set `repeat-displays: false` to turn this off.

**Sneak-right-click a bottle, food item, disc, artifact, arrow, dye, miniature plant, lantern, building sample or treasure with a brush in your main hand and an empty offhand.** It swaps places with the next piece clockwise when viewed from above. Follow the piece with the brush to move it again. With two pieces, either one swaps the pair. A single item stays put.

The brush takes no damage. Names, effects, facing and the new order survive restarts. A soft brushing sound confirms the swap. Use a feather on a book pile instead.

## Tabletop disc collections

**Hold a music disc in your main hand and a stick in your offhand**, then sneak-right-click the top of a solid block. Add up to four discs to the same spot. The discs lie flat and stay silent. Jukeboxes keep their normal controls.

Use a brush to swap neighbors or a stick in your main hand to turn the discs. Right-click with empty hands to pick up one. In Survival, sneak-punch with an empty main hand to retrieve the whole collection. Each placed disc costs one in Survival. Names, order and facing survive restarts.

**Hold paper, aim at a disc and press sneak** to compare the collection. A private list shows each track’s description, length and jukebox comparator output. It skips hidden tooltips and concealed playback details. The check takes no items and leaves the discs silent. It requires `world-displays` and `redstone-labels`.

## Tabletop artifacts

**Put a stick in your offhand and a pottery sherd, smithing template or banner pattern in your main hand.** Sneak-right-click a solid top. Add up to four finds in any combination. Try a Heart sherd beside a Bolt template and a Flow banner pattern.

Use a brush to swap neighbors, turn the collection with a stick or pick up a single piece with empty hands. Survival placement costs one item. Names, order and facing survive restarts. Aim at a collection with paper and press sneak to count matching sets. Use `/lv locate missing` with an empty main hand to find missing pieces on nearby shelves.

To [price template copies](#copy-a-smithing-template), hold a crafting table and press sneak at the template. Set `place-artifacts: false` to disable new artifact displays and additions.

## Tabletop arrows

**Put a stick in your offhand and sneak-right-click a solid top with an arrow.** Lay out up to four ordinary, spectral or tipped arrows at a practice range. Each placement uses one arrow in Survival. A brush swaps neighbors and a stick in your main hand turns the group. Right-click one with empty hands to pick it up with its effects intact.

**Hold a feather, aim at an arrow and press sneak** to compare effects by slot. Try a spectral arrow and two tipped arrows with different durations. The private list uses standard Glowing time for spectral arrows and the listed durations for tipped arrows. Hidden details stay out of the list. This uses `potion-readings` and `world-displays`.

Aim at the display with paper and press sneak to count matching arrows. Try two different tipped varieties. Repeating a display uses the matching effects in your inventory. You can also [pack it in a bundle](#rearrange-a-group). Set `place-arrows: false` to disable new arrow displays and additions.

## Tabletop dye palettes

**Hold dye in your main hand and a stick in your offhand.** Sneak-right-click a solid top once per dye. Try two white dyes, one blue and one red. Each piece occupies one of four spots and costs one dye in Survival. Put away the stick to use dyes normally.

**Preview the mix.** Hold leather armor, leather horse armor or wolf armor in your main hand and leave your offhand empty. Aim at any dye on the palette and press sneak. A private preview shows the current color, one square per dye and the mixed color with its hex code. Repeated colors count each time. Swap in a different piece of gear to see how its current color affects the result.

To craft that color, put the armor and each dye in separate crafting slots. Rearranging the same dyes does not change the mix. The preview leaves both the palette and the gear in place. It follows the [armor design settings](#armor-designs).

Use a brush to rearrange the palette or pick up a single color with empty hands. Press sneak with paper to check your supplies, including duplicate colors. You can [pack the palette](#rearrange-a-group) into a bundle to take it with you. Set `place-dyes: false` to stop new placements and additions.

## Tabletop lanterns

Hold a **lantern in your main hand and a stick in your offhand**. Sneak-right-click a solid top to set down up to four small lanterns together. Try a regular lantern, a soul lantern and two stages of copper. Each costs one lantern in Survival. Put the stick away to place normal lantern blocks.

**The glow is decorative.** Only the models look lit. The surrounding light level stays the same, and copper keeps its finish. Aim at a lantern with paper and press sneak to count matching supplies. Use a brush to rearrange the group or right-click with empty hands to pick up one lantern.

## Tabletop plants

Put a **flower pot in your offhand** and a plant in your main hand. Sneak-right-click a solid top to set down a miniature potted plant. Repeat on the support or a miniature to group up to four plants. Try a poppy, a cherry sapling, a cactus and a flowering azalea. Any plant that fits in a vanilla flower pot works.

The flower pot is a reusable tool. Each miniature costs one plant in Survival. The display stays as planted, so saplings never grow and eyeblossoms keep their current form. Put away the pot for normal planting.

Use a brush to swap neighbors. Right-click with empty hands to take a plant back with its original name, or sneak-punch in Survival with an empty main hand to collect the garden. Only the plants come back.

Aim at the garden with paper and press sneak to [check your supplies](#miniature-building-samples). A garden with two poppies and one cactus needs two poppies per set. Seven poppies and two cacti in your inventory will make two more gardens.

## Miniature building samples

Hold a **building block in your main hand and a stick in your offhand**. Sneak-right-click a solid top face to place a miniature of that material. Repeat on the support or on a miniature to compare up to four blocks side by side. Put away the stick to build normally.

Try cherry planks, white wool, light blue stained glass and blue glazed terracotta. You can also use concrete, concrete powder, plain terracotta, glass, tinted glass, logs, Nether wood stems, brick blocks, ores and ancient debris. Each miniature uses the block's default appearance. Glass panes, slabs, stairs, containers and infested blocks are excluded.

For a stone wall, line up **stone, cobblestone, polished andesite and deepslate tiles**. Compare another finish by holding one new sample with a brush in your offhand and sneak-right-clicking a miniature. Try tuff, sandstone, quartz, prismarine, blackstone, basalt, sulfur or cinnabar.

Use the brush to swap positions or a main-hand stick with an empty offhand to turn the patterns. Right-click with empty hands to take one, or sneak-punch with an empty main hand in Survival to take the palette. Each sample costs one block in Survival. The stick stays with you. Named blocks keep their names across restarts.

**Hold paper, aim at a display and press sneak without clicking** to compare building samples, plants, lanterns, artifacts, arrows, dyes or treasures with your supplies. The private list shows each distinct item once and counts how many complete sets you can make. Repeated pieces show the number needed per set. Green means enough for one set, yellow means short and red means none left.

Counts include matching stacks in your inventory, hotbar and offhand. Names and other item details must match. Hidden pieces are skipped and suppress the set total. Single pieces show their count alone. This requires `world-displays` and respects `/lumiview hide activity`.

## Placeable tools

Hold a **tool in your main hand and a stick in your offhand**, then sneak-right-click the top of a solid block to lay the tool flat. The stick stays with you. Without the offhand stick you can keep using tools normally. Axes, pickaxes, shovels, hoes, swords, spears, bows, crossbows, tridents, maces, shears, fishing rods, brushes and flint and steel are supported.

Each tool gets a space of its own. To turn it, switch the stick to your main hand, empty your offhand and sneak-right-click. Right-click with empty hands or punch to retrieve it. The stored item keeps its damage, name and enchantments in `potions.yml`. Creative placement and removal are free and return no items.

**Make a desk clock** with the same gesture. Hold a clock in your main hand and a stick in your offhand, then sneak-right-click a tabletop. Aim at the clock to read world time and moon phase. Put away the stick when checking cooking or brewing timers.

## Placeable treasures

To repeat a design, aim at the pieces with paper and press sneak for a [supply check](#miniature-building-samples).

**Sneak-right-click the top of a solid block** with an iron, copper, gold or netherite ingot, diamond, emerald, lapis lazuli, amethyst shard or nether quartz. Mix up to four pieces on one block. Bars, cut gems and crystals have separate pickup targets. Aim at one to see its tooltip, then right-click with empty hands or punch to take just that piece.

Sneak-right-click with a stick in your main hand and your offhand empty to turn the pieces. In Survival, sneak-punch with an empty main hand to collect them all. Each placement costs one item and keeps its name and metadata in `potions.yml` across restarts. Creative players can decorate and remove displays without spending or receiving items.

## Placeable foods

Sneak-right-click a solid block’s top face with food in either hand to set it down. Place up to four foods together by repeating the gesture on the support or an existing item. Right-click with an empty hand or punch to pick up the targeted item. Set `place-foods: false` if you prefer normal sneak-click actions with foods such as carrots and berries.

**Hold paper, aim at a dish and press sneak** to compare the menu. Each row shows one serving’s food points and saturation, in display order. Try bread, a baked potato and a golden carrot. Two food points fill one hunger icon. These are base values before caps or extra effects. The menu skips concealed items and leaves the meal in place.

**Hold food in your main hand and paper in your offhand**, aim at a surface within six blocks and press sneak to preview one serving without eating it. At 18 food and 3.5 saturation, bread shows **18 → 20** and **3.5 → 9.5**. Saturation caps at the new food level. At full hunger, ordinary meals show **Full**. Foods you can still eat, such as a golden apple, keep showing the estimate. Extra effects and server adjustments can change the result.

**Aim at a cake with paper and press sneak** to see how many slices remain and preview one slice. A fresh cake has seven slices, including one with a candle. Each slice gives two food points and 0.4 saturation before caps. The cake and candle stay in place.

These private readings require `world-displays` and `food-readings`. The tabletop menu also requires `placed-items`. Use `/lumiview hide activity` to hide personal readings.

## Placeable bottles

**Hold paper, aim at a group of potions and press sneak** to compare their effects, levels and listed durations in display order. Try swiftness, swiftness II and a lingering version. The preview includes the bottle’s duration scale. Splash distance and time in a cloud can change the effect you actually get. You see up to two effects per potion, with a count of any others. Concealed potions and non-potion bottles are skipped. This private reading requires `world-displays`, `placed-items` and `potion-readings`.

- Hold a normal, splash, or lingering potion, dragon’s breath, honey bottle, experience bottle, ominous bottle, or empty glass bottle in either hand and **sneak-right-click a block** to place a decorative bottle in the adjacent air space. It needs a block with a full supporting top face beneath it; click the top of a solid block for the usual placement.
- Bottles are compact, slim 3D models with one glass display per body layer, stepped shoulders, hollow necks, simple lips, and wooden stoppers. Colored stained glass gives the liquid translucent edges, with a small matching solid core for stronger color. Glass and liquid pieces have tiny separations to avoid overlapping transparent faces. They use block displays, like Lumistones. Splash bottles have an offset neck; lingering bottles have a wider body and darker stopper. Dragon’s breath has magenta contents, honey is orange, and experience is lime green, and ominous bottles have black contents with a dark stopper. Empty glass bottles are open and contain no liquid. Potion liquid uses the closest vanilla stained-glass color to the potion’s effective color, including custom colors. No resource pack is required. Existing placed potions adopt the model on reload.
- Up to **four bottles share one block space**, arranged in staggered clusters like candles rather than a square grid. Sneak-right-click an existing bottle while holding another bottle to add it, or click the supporting block again. Different bottle types and item metadata can be mixed; bottles and books cannot share a space. The gesture suppresses drinking or throwing, including when placement fails. Sneak-clicking a block also suppresses the bottle’s usual use, such as collecting honey from a beehive.
- Survival placement consumes one bottle from the held stack. Its effects, color, name, and other item metadata are preserved. Right-click without a bottle-placement gesture, or punch, to retrieve the specific bottle you target; a full inventory drops the returned item nearby. Creative placement/removal does not consume or return items. Adventure and spectator players cannot place or retrieve bottles.
- In Survival, **sneak-punch with an empty main hand** to collect the whole bottle group, book pile, treasure group or food display. You get the targeted item first. Anything that won't fit drops beside the display. If the server rejects an overflow drop, the undelivered items stay in the display. Free up space and try again. An ordinary punch still takes one item.
- Removing/moving its support, or filling the bottle's space with a block or fluid, drops every saved bottle in the group within half a second while the chunk is loaded. If another plugin rejects the drop, LumiView keeps the undelivered items and retries after ten seconds. Restoring the support and clearing the space lets the display reappear immediately.
- All bottles are stored in `plugins/LumiView/potions.yml` and survive restarts and chunk/world unloads. Like Lumistones, their display entities are rebuilt from saved records rather than saved as independent world entities. Back up this file with the world.
- Each saved entry uses either a single `item` or an ordered `items` list, with one unit per slot. If LumiView reports a malformed entry at startup, keep the original file and restore a known good backup. The loader refuses to discard conflicting items, trim stack counts or guess an invalid rotation.

## Placeable books

- Hold a regular, enchanted, writable (book and quill), written, or knowledge book and **right-click the top of a solid block** to place it. No sneaking is required, and either hand works. Books face the player when placed, with a broad leather binding along the book’s own left edge, wrapping onto the top cover. They have textured cloth covers, a contrasting leather-style inset and emblem, decorative borders, corner protectors, page-edge lines, spine bands, and a ribbon bookmark; cover colors distinguish the book types.
- Clicks on the sides, underside, or a top surface without full support keep their normal behavior. You can still insert books into chiseled bookshelves or use a lectern.
- **Right-click the pile while holding another book** to add it on top, up to **four books per pile**. Each book is 3/16 of a block thick; a full pile is ¾ of a block tall. Existing larger piles keep their bottom four books and drop the extras when their chunks load. You can mix book types, names, enchantments, and written contents. Clicking the supporting block also adds a book to the pile in the adjacent space. Bottles and books cannot share a space.
- Right-click with no book in either hand, or punch, to retrieve **one book from the top**. Hover labels show the top book’s tooltip and the number of books in the pile.
- **Sneak-right-click a book pile or food display with a stick in your main hand** to turn the items a quarter turn in place. Leave your other hand empty or hold paper to reverse the turn. The new facing survives restarts. The stick is reusable, and this gesture leaves bottles alone.
- **Sneak-right-click a pile with a feather in your main hand** and an empty offhand to move the top book to the bottom. Hold paper in your offhand to go back one book. You hear a page turn. Hover to see the new top book. The order survives restarts, and you keep the feather. A single book stays put.
- Survival placement uses one held book. Every book retains its own pages, author, title, enchantments, and other metadata. Creative placement/removal follows the same no-cost/no-return behavior as bottles.
- For a public library, set `read-placed-books: true` and restart. **Sneak-right-click with both hands empty** while aiming at a pile within five blocks to read the signed book on top without taking it. Walls block reading and spectators cannot open pages. Ordinary right-click still picks it up. Unsigned books stay on the usual retrieval path. This option is off by default.
- For a **pile index**, set `book-pile-index: true` and restart with `world-displays` enabled. Hold paper, aim at two or more books within six blocks and press sneak. The private list shows the top book and how many feather turns bring each other book to the top. A hidden title leaves a gap in the count. The pile stays put and the index grants no access to pages. Only enable this for public piles because it reveals names below the top book. It is off by default and independent of `read-placed-books`.
- **Read a lower book without rearranging the pile.** Public libraries can also enable `read-indexed-books: true` alongside `book-pile-index`, `read-placed-books` and `world-displays`. With paper still in your main hand, put one to three feathers in your offhand to match a number in the index. Sneak-right-click the pile within five blocks. For example, two feathers open the signed book two places below the top. Hidden entries and drafts stay private. This gesture never takes a book, even when reading is disabled.
- Removing the support or obstructing any space occupied by the pile drops **all books in the pile**. Protection checks, full-inventory handling, and restart/chunk-load recovery work as they do for bottles.
- With `world-displays` and `inventory-animations` enabled, only the player inserting or taking a book at a lectern sees it move. Books with hidden tooltips skip this animation.
- Books share the existing `plugins/LumiView/potions.yml` storage file, with an ordered list per pile. Existing bottle records remain compatible.

## Respawn anchors

After adding glowstone to a respawn anchor or respawning at one, look above the anchor for its remaining charge count. Only you see the reading. A full anchor shows **Full** in green and spending the last charge shows **Empty** in red. The label reports charge only. Normal dimension and respawn rules still apply.

These hints require `world-displays` and respect `/lumiview hide activity`. Set `anchor-charge-hints: false` to turn them off server-wide.

## Redstone controls

**Check a container’s comparator signal.** Put a comparator in your offhand and close a chest, barrel, shulker box, hopper, dropper, dispenser, furnace, smoker, blast furnace or brewing stand. Your action bar shows the fill signal and the number of occupied slots. In an otherwise empty hopper, 45 stone gives **2/15** and 46 gives **3/15**. A full stack of 16 ender pearls fills a slot just as much as 64 stone.

This reads the inventory you just opened, including both halves of a double chest. Only you see the reading. It skips locked storage, unresolved loot, concealed stacks and spectator views. For a trapped chest, the number measures fullness independently of the open signal.

**Tune a sorter.** Keep the comparator in your offhand and hold a sample in your main hand when closing ordinary storage. In a hopper with 41 stone and four renamed filler items, hold stone and look for **Add 1 → 3/15**. Green means you hold enough in that stack. Yellow shows the total needed even if it takes several stacks. **No rise** means there is too little room for that item to raise the signal.

The estimate fills matching stacks in slot order, then uses empty slots. It moves nothing. Furnaces, brewing stands, crafters and shulker boxes inside shulker boxes skip this estimate.

**Test a crafter.** Keep the comparator in your offhand, disable four slots and put one item in a fifth. Close the menu to see **5/15 · 1 occupied · 4 disabled**. Each disabled or occupied input contributes one, up to nine. A full stack still counts as one and the preview result adds nothing.

**Time a circuit.** Hold a redstone torch with a clock in your offhand. Aim at dust, a repeater, a switch or another component that shows power and tap sneak. Keep the clock in place and watch the action bar for ten seconds. Tap sneak at the same component to finish early. Choose another to restart, or put away the clock to cancel. Stay within eight blocks.

**Pulses 3 · High 4t · Cycle 10t** means three starts, four game ticks for the last completed pulse, and ten game ticks between the last two starts. A redstone tick is two game ticks. The meter samples the component's own powered state once per game tick. Changes between positive strengths stay in the same pulse. A signal already on when you start and pulses entirely between samples do not count.

**Follow redstone dust around a corner.** Aim at the dust with a redstone torch and press sneak. **Wire · N↑ W** marks two arms, climbing north in orange and heading west in aqua. A single dot in the middle means the dust is in its dot shape. This reads the visible shape on one block, so a side arm can also lead down a step.

**Trace a repeater or comparator.** Hold a redstone torch, aim at the component and press sneak. Follow **Flow · west → east** from the aqua input dot to the larger lime output dot. Orange marks both side inputs. Try locking a repeater from one side or switching a comparator to subtract mode and checking again. The markers show direction even while the circuit is off.

**Trace a junction.** Aim at a rail with a redstone torch and press sneak. Two dots mark the ends of the selected rail. Flip a nearby switch and check which way the curve points now. On slopes, the orange dot marks the high end. Powered rails show whether they boost or brake. Detector and activator rails show whether they’re on. The check leaves the track alone.

Adjust a repeater, comparator, lever or daylight detector to briefly show its new delay or mode above the block. Automatic power changes do not trigger labels. Set `redstone-labels: false` to disable these hints independently of other `world-displays` effects.

**Sneak-right-click with a compass in your main hand** for a private two-second reading. Dust, weighted plates, targets and daylight detectors show signal strength. Sculk sensors also show their listening range and last vibration frequency, if any. Repeaters show delay, power and lock state. Comparators show mode and power state. Other blocks with a powered flag show whether it is on or off. This uses the same `redstone-labels` setting.

To check a circuit without clicking, **hold a redstone torch, aim at a component within six blocks and press sneak**. Try a note block to read its instrument, tuning and power without playing or retuning it. A mob head shows the head type instead of a pitch. Copper bulbs show light and power separately, so you can tell when a pulse has left the bulb lit. Lamps and redstone torches show whether they're lit. Pistons show whether they're extended.

Use the same tools to trace an item sorter. Hoppers show their output direction and whether they're locked. Droppers, dispensers and crafters show their output direction and trigger state. Crafters also indicate when they're crafting. Observers show which side they watch and which side sends a pulse. These readings use visible block states and never inspect inventory contents.

To plan a comparator circuit, try a cake, hive, bee nest, composter, cauldron, respawn anchor, End portal frame or copper bulb. The reading shows the signal a comparator can pick up, out of 15. A full cake starts at 14 and loses two per slice. A copper bulb outputs 15 while lit, even after its input turns off.

**Aim at a chiseled bookshelf with a redstone torch and press sneak** to see its last used slot and comparator output. A fresh shelf reads 0. The top row gives 1 through 3 and the bottom row gives 4 through 6, left to right. Removing a book also sets the signal. This check leaves the books alone and works with `read-chiseled-books: false`.

**Aim at a jukebox with a redstone torch and press sneak** for the disc’s total length and comparator output, even after playback ends. The check leaves playback alone. An empty jukebox reads 0. Discs with hidden tooltips or hidden playback details give no reading.

To pick a disc for a circuit, **hold the disc in your main hand and a redstone torch in your offhand**. Aim at a nearby surface and press sneak. Compare the readings before putting a disc in the jukebox.

**Aim at an item frame with a redstone torch and press sneak** to read its signal without rotating it. Empty frames read 0. The eight rotation steps of a filled frame read 1 through 8. This also works on glow frames. Fixed frames are marked. The value belongs to the frame itself. A comparator still needs the correct placement to detect it.

## Personal visibility

Open **`/lumiview help settings`** to see your saved choices in chat. Click **Show** or **Hide** on one row, then **Refresh** to see the updated list. You can edit individual groups while the global switch is off.

To keep your own feedback while limiting what others see, enable **Inventory privacy** in Settings or use `/lumiview privacy on`. Check it with `/lumiview privacy` and restore sharing with `/lumiview privacy off`. This setting starts off and persists across reconnects independently of your display choices.

Use `/lumiview hide` or `/lumiview show` to set your preference for holograms and item animations. Repeating either command keeps the same setting. Use `/lumiview status` to check it or `/lumiview toggle` to switch it.

Add a group name to any of the four commands to adjust just that group. For example, `/lumiview hide drops` keeps your other labels, and `/lumiview status drops` checks the saved setting. Use Tab to complete a group name.

Hiding `hover` ends your item presentation. Hiding `activity` clears your marker, measurements, inspection hints and harvest totals. Hiding everything does both. Showing labels again or respawning starts fresh.

Use **`/lumiview hide animations`** to stop moving items while keeping inspection text and stationary previews. This affects only your view. Use `/lumiview show animations` to bring them back. Animations also require `activity` to be on. Turning activity off and back on preserves your animation choice.

| Group | What it controls |
| --- | --- |
| `hover` | Item presentations, shelf finder sparkles and directions, and tooltips on shelves, chiseled bookshelves, placed items, item frames and armor stands |
| `drops` | Floating item names, counts and despawn timers |
| `blocks` | Furnace, brewing stand, beacon, hive, jukebox, lectern and campfire displays |
| `workstations` | Item previews and status text above open menus |
| `activity` | Temporary hints, inspections, player games, inventory animations and transfer effects |
| `animations` | Moving items between players and containers, armor stands or lecterns |

Your choices survive reconnects and server restarts. The global `/lumiview hide` switch remembers your group choices, and `/lumiview show` restores only the groups you enabled. Server settings still apply. All four commands use the `lumiview.toggle` permission, granted by default. Shelf previews and placed models remain visible.

## Measure a build

Hold **string in your main hand**, aim at a block within 12 blocks and press sneak. Release sneak, aim at the opposite corner and press sneak again within 30 seconds. You can walk between marks. Only you see the result. It shows the X, Y and Z dimensions and how many blocks would fill the entire box, including both corners. A 5 × 3 × 4 box shows **60 blocks**, even if the interior is empty.

**For distant corners, zoom with a spyglass in your main hand and string in your offhand.** Press sneak to measure a visible block up to 64 blocks away. You can mix both gestures. Mark the roof through the spyglass, then switch to string in your main hand and a building block in your offhand to price the wall from the ground. Aiming at open sky with the string resets the measurement and leaves any existing distance marker alone. Long-range measurements also require `spyglass-pins`.

**To compare several spans from one point**, make a [spyglass marker](#spyglass-markers) or copy a friend's. Hold the spyglass in your main hand and string in your offhand. **Keep the spyglass down** and press sneak at each endpoint within 64 blocks. Each reading starts at the marked block. Your marker keeps its original timer and any separate two-corner measurement stays in progress.

**Try different plans from that marker.** Keep the spyglass down and replace the offhand string with any of the tools below or a sample block. Press sneak to preview a roofline with an arrow, check a staircase with leather boots or price a wall with stone. Aim at another block and repeat to compare. Zooming with those items places a new marker.

**Hold a sample block in your offhand when marking the second corner** to see the number of full stacks and spare blocks. An 8 × 5 × 4 box takes 160 blocks, or **2×64 + 32** with stone. Its hollow shell takes 124 blocks, including the floor and roof. The estimate assumes one item per block and uses the sample's stack limit.

**Build just the frame.** The same box takes **52** blocks along its twelve edges. You can see how many more you need on the **Frame** line. Corners count once. This line appears on three-dimensional builds where the frame saves materials.

The last line counts matching blocks in your inventory, hotbar and offhand. With 128 stone in this example, you'll see **Have 128 · Fill needs 32 · Shell ready**. Named blocks and other custom items count only when they match the sample. Blocks inside bundles, shulker boxes or nearby storage stay out of the count.

For a **flat wall or floor one block thick**, mark the opposite corners to price just the border. An 8 × 6 floor needs 48 blocks to fill, or **24** around the edge. Each corner counts once. You only see the border or shell estimate when it saves blocks.

**Put a glow ink sac in your offhand for the second mark** to see a brief dotted outline of the box. Larger aqua dots mark its eight corners. Long edges use wider spacing. Only you see the particles, and your client particle settings can limit them.

**Swap hands to redraw the box.** With the glow ink sac in your main hand and string in your offhand, press sneak from a different angle. The edges flash again and the dimensions appear above your hotbar. You can do this for one minute after measuring, even while marking the next box.

**Use glowstone dust in your offhand to find the center.** An orange outline marks the middle blocks. The text gives directions from your second mark. For an 8 × 5 floor marked from northwest to southeast, look **3–4 west · 2 north** from the second corner. An even span has two middle blocks. The directions still work if the center is too far away to see.

**Size a map wall with an item frame or glow item frame in your offhand.** Mark opposite corners of one vertical wall. Each backing block needs a frame and an empty map. The outline shows the wall and the reading shows how much ground the maps can cover. Keep the frame in your offhand, hold one to four paper in your main hand and run `/lv measure list` to budget for zooming every map at a cartography table.

For a three-wide, two-high wall at zoom 2, you'll need six frames, six empty maps and twelve paper. That covers 1,536 × 1,024 blocks with adjacent, unrotated panels. See [Plan a map wall](#plan-a-map-wall) to find the next panel.

**Use a lead in your offhand to trace a circle or oval.** Mark opposite corners of a flat wall, floor or ceiling, 3–31 blocks per side. A dot marks each block of the rim. A 9 × 9 square gives a circle with a **24-block rim** or **69 blocks filled**. On a wall, lime dots mark the upper arch, including the middle row for odd heights. Follow just those 13 dots for a rounded doorway.

**Space posts or lamps with sticks in your offhand.** Mark a straight row or vertical column. Hold one stick per post, from 2 to 64, including both ends. Yellow dots show the positions, and the reading counts empty blocks between posts. With **5 sticks across 18 blocks**, place posts at **1, 5, 10, 14 and 18**. Count from the west, north or bottom end. Reversing the marks gives the same layout. For up to ten posts across 999 blocks, you’ll also see the numbered positions.

**Trace a path or roofline with an ordinary arrow in your offhand.** Mark the two ends with string. Lime dots pick one block per step along the longest axis, including the endpoints. A diagonal across a 9 × 5 wall uses **9 blocks**. The straight distance between the two block centers is **8.94 m**. The dots can touch corner to corner. Allow extra blocks for a connected walkway.

**Use a spectral arrow for a connected border.** Orange dots add the steps needed for every block to share a face with the next. Across a 5 × 5 floor, the ordinary arrow marks five blocks and the spectral arrow marks nine. Swap arrows and click **Refresh** on `/lumiview measure` to compare.

Both lines can rise, cross a floor or span all three axes at once. Long lines initially show the last 64 positions. **Walk along the line and refresh `/lv measure`** to mark the stretch near you. The chat message counts the marked positions from your first block. Follow the same plan with `/lv measure view` while a nearby builder shares it. Check for obstacles and headroom yourself.

**Check supplies for a rim, line or row of posts.** Keep the lead, arrow, spectral arrow or sticks in your offhand. Hold a sample block in your main hand and run `/lv measure list`. Count the whole rim for a circle or oval, one block per post or every block along a line, including the parts outside the preview. A 9 × 9 circle needs 24 blocks around the rim. Try `/lv measure view packed` to check your own packed supplies against a friend's shared shape.

### Plan a dome

Hold **string** with **one snowball in your offhand**. Press sneak at opposite corners of a level floor, 3–31 blocks per side. The first layer starts one block above the floor. Each dot marks a block to place. Aqua columns continue upward and lime dots finish a column. The floor stays open.

Change the snowball count and run **`/lv measure`** or click **Refresh** to see another layer. A full stack of 16 always shows the top. A 9 × 9 dome needs **105 blocks** across five layers of 24, 24, 20, 24 and 13. A rectangular footprint makes an oval dome with the shorter side setting the height.

Click **Supplies** for the whole dome in snow blocks. To build in glass, keep the snowballs in your offhand, hold glass in your main hand and run **`/lv measure list`**. The same controls work on a [shared measurement](#share-a-measurement). Each player picks their own layer.

### Plan a scaffold walkway

Hold **string** in your main hand and **one scaffolding per block of height** in your offhand. Mark two ground blocks on a straight, level row. Orange dots show tower bases. Aqua dots show where the tops meet the walkway. Use sturdy ground under each tower and leave room above it. The plan checks the build height limit and assumes the space is clear.

Build all the towers first, including both ends. Then work inward from each tower, extending at most six blocks per side. For a 15-block row and five scaffolding in hand, build five high at positions **1, 8 and 15**. You need **27 scaffolding** in total because the three tower tops are part of the walkway.

Swap the offhand stack and run `/lv measure` to change height. **Copy list** covers the whole route. For longer walks, refresh near each section to see up to 32 towers at a time. On a wall or box, scaffolding still works as a regular sample block.

**Check a walkway as you build.** Aim at placed scaffolding within six blocks, hold bamboo in your main hand and press sneak. A tower on sturdy ground shows six more blocks of horizontal reach. Four steps out along a single arm, it shows two. At six steps, add support before extending farther. This reads the current block’s support distance. Other towers can support the next section. Your saved measurement stays available.

### Plan a gable roof

Hold **stairs in your main hand and string in your offhand**. Aim at opposite corners of the top of your walls and press sneak at each without clicking. Mark a level rectangle at least 2 × 2. The roof starts one block above the marks and spans exactly that footprint. Include any overhang in your marks.

Orange dots show stairs rising inward from both sides. The ridge follows the longer side, running east–west on a square. Odd widths leave a central row for bottom slabs, marked in aqua. A 7 × 11 roof needs 66 stairs and 11 matching slabs. An 8 × 11 roof needs 88 stairs.

For a lower roof, **switch the stairs to slabs** and refresh `/lv measure`. Start with bottom slabs at both eaves. Alternate bottom (aqua) and top (lime) slabs as you work inward. The same 7 × 11 footprint takes 77 slabs and rises 2 blocks. The stair version rises 3.5 blocks including its ridge.

Walk along the ridge and refresh `/lv measure` to see the cross section near you and **Copy list** for the full roof. The guide shows up to 32 blocks across and 16 along. Swap hands for the ordinary block estimate. You can also try the roof on a shared measurement with your own stairs or slabs and string.

### Plan stairs

With leather boots in your offhand, use string to mark the floor blocks at the bottom and top. The plan leaves those blocks in place. Orange dots mark upright stairs, aqua dots mark full blocks and a larger lime dot marks a level turn. Each dot sits just above the planned surface. Face uphill when placing stairs.

Try an upper floor **4 east, 3 north and 5 up** from the lower one. Add three stairs facing east, one full block for the landing and two stairs facing north. Mark the top first to move the landing to the other corner. The route always follows X first from your first mark.

Keep the boots in your offhand, hold the stairs you want and use **`/lv measure list`**. The list includes matching full blocks for all level sections. The route above takes **5 oak stairs and 1 oak plank** with oak stairs in hand, or **5 quartz stairs and 1 quartz block** with quartz stairs. The two floor marks are already in place.

Long staircases show up to 64 nearby positions. Walk and refresh `/lv measure` for the next stretch. Check for headroom and obstacles yourself. The plan counts only the path between the marks and leaves terrain untouched.

### Plan a minecart track

Put a plain minecart in your offhand and use string to mark the support blocks under the first and last rails. Both stations count toward the total and stay flat. Aqua dots show flat rails, orange dots sit halfway up slopes and a lime dot marks a curve. Use an ordinary rail for the curve. Reverse the marks to route around the opposite corner.

Try the staircase example above. You need **8 rails**, including 5 slopes. The track climbs east three times, turns north on level ground and climbs twice more. Walk and refresh `/lv measure` to see up to 64 nearby rails. You can also plan from a spyglass marker. Check support, clearance, power and nearby junctions as you build.

**Switch to a furnace minecart** in your offhand and refresh for a powered track. Use powered rails everywhere except the lime curve. Supply redstone directly at each red dot, for example with a redstone block under the rail. One input reaches eight more powered rails in each direction. Try 17 rails in a straight line, then 18. The second line needs two inputs. A curve breaks the signal, so the plan starts a fresh count after the turn.

### Plan a redstone wire

With redstone dust in your offhand, mark the first and last support blocks at the same height. Count the first support as 1. Follow X first, then Z. A lime dot marks the turn. Put dust there so the signal can turn. Reverse the marks to use the other corner. Red dots mark up to eight repeater positions near you. Point the repeaters along the path toward the second mark. Walk along a long run and click **Refresh** on `/lv measure` to see the next stretch.

Try marking a second support **15 east and 15 south** of your first mark. This 31-block path turns on block 16. Put repeaters on 15 and 30, facing east and south respectively. A straight run of the same length needs only one repeater because it can go on 16.

The plan assumes power 15 at the first dust, default repeater delays and no side inputs. A 32-block row takes **30 dust and two repeaters**, on blocks **16 and 31**. The second repeater moves back one block so the row ends with dust at power 15. The reading includes the final power and delay in redstone ticks.

### Recall a measurement

**Run `/lumiview measure` within one minute** to recall the last two-corner measurement in private chat. Swap the item in your offhand and click **Refresh** to redraw the shape, find the center or check your current supplies. You can put away the string. Refresh keeps the original timer and leaves any new first corner alone. Spans from a reusable spyglass marker stay separate.

Press sneak while aiming at open sky with the string or run `/lumiview measure clear` to reset both the first corner and the saved result. They also clear on death, changing worlds, disconnecting or hiding activity. The tool uses no items, leaves right-click available for tripwire and never reads the blocks between corners. It requires `world-displays`, respects `/lumiview hide activity` and can be disabled with `block-measurements: false`.

**Move a plan.** Aim at a new first corner within 12 blocks and use `/lv measure move`. Both corners and any checkpoints shift together. Put a glow ink sac in your offhand to see the outline at the new site. Only the preview moves. No blocks are read at the other end or placed anywhere.

Move your own private measurement before sharing or starting a run. Moving it resets course records and keeps the original expiry time. A move past the world border or build height leaves the plan in place.

**Turn a plan.** Use `/lv measure rotate` for a quarter turn right, `/lv measure rotate left` for a left turn or `/lv measure rotate half` for 180°. Use `/lv measure mirror x` to swap east and west, or `/lv measure mirror z` to swap north and south. Mirror defaults to X. The first corner stays put. The other marks turn around it without changing height. After any move or turn you can click **Left**, **Right**, **Flip X** or **Flip Z** to try another layout.

The preview is recalculated from the new marks. For example, a wire still runs along X first. As with moving, changes reset course records and keep the original timer.

**Reverse a route.** Run `/lv measure reverse` to swap the two corners and reverse checkpoint order. For a return race, finish your run, reverse the course and start at the new aqua square. With a clock or redstone dust in your offhand you can also click **Reverse** on the private preview. An angled wire bends at the other corner. Reversing resets the course records and keeps the same deadline.

**Copy a route’s shopping list.** Run `/lv measure` or `/lv measure view` with a minecart, furnace minecart, scaffolding or redstone dust in your offhand. Hover over **Copy list** to preview the materials, then click to copy them for a book and quill. The list covers the entire run. It includes one redstone block per direct input for powered track and assumes a wire already has a power source. Bring your own support blocks.

**Check what you still need.** On any plan with **Copy list**, click **Supplies** or run `/lv measure list`. The private checklist counts visible items of each material in your inventory, including both hands. Use `/lv measure packed` to include accessible shulker boxes and bundles one level deep. **Copy missing** gives you just the shortfall.

For example, start a 7 × 11 oak stair roof with 64 oak stairs in hand and 11 oak slabs in your bag. The checklist shows the slabs ready and 2 stairs missing. If item presentations are enabled, empty your main hand and click **Nearby** or **Private** to draft a request for 2 stairs. Review it before sending. Aim at your helper for a private request. The checklist itself shares nothing.

### Time a run

1. Hold string. Aim at the floor and tap sneak to mark the start. Mark a finish at least five blocks away horizontally within 30 seconds.
2. Stand on the start and run **`/lv measure time`**. Stay inside the aqua square through the three-second countdown.
3. At **Go!**, run or ride through the lime square. Both zones are three blocks wide and allow room for mounted players. Your time appears privately in chat. Return to the first mark and click **Again** for another attempt.

**Run out and back.** Start with `/lv measure lap` or click **Lap** on the clock preview. Cross lime to get a split time, then return through aqua. Chat shows your total and both legs. A lap has its own personal best. Use `/lv measure time stop` to cancel either route.

**Add a slalom.** After marking both ends, aim at a floor block within 12 blocks and use `/lv measure checkpoint`. Or hold a clock in your main hand with string in your offhand and tap sneak at each checkpoint. Add up to four orange squares in the order you want to visit them. Leave at least five blocks horizontally between every pair of marks. Use `/lv measure checkpoint undo` for the last one or `/lv measure checkpoint clear` for all of them.

Visit each orange square in order before crossing lime. On a lap, go back through the checkpoints in reverse order before finishing in aqua. Try marking two points on opposite sides of the direct path, then run straight to lime. The timer should keep pointing you to the first orange square. A clock preview shows the route before you start.

Edit checkpoints before sharing or starting a run. To edit a shared course, stop sharing first. Editing resets the course’s personal bests and keeps the original one-minute deadline. Guests follow the same checkpoints, including on group starts.

**Beat your time.** After your first finish, the countdown message shows your personal best for this measurement. Each new finish shows how much faster or slower you were, or that you tied. Times stay private and disappear when the course expires, is cleared or is marked again.

**Check your pace.** Orange checkpoints show how far ahead of or behind your best run you are. Hover over **Copy splits** at the finish or click it to paste the times into a book and quill. Each time is measured from **Go!**. On a lap, `#2` is the second checkpoint going out and `R2` is the same square on the return. A minus sign means faster than your previous best at that point, a plus sign means slower and `=` means even. The reference is your fastest complete run on this route.

**Preview the route.** Put a clock in your offhand when marking the finish. Look for the aqua start, lime finish and a bearing with horizontal distance and elevation change. You can also put the clock in your offhand later and use `/lv measure` or `/lv measure view`. Click **Time run** at the start.

The timer uses server ticks and checks your path every tenth of a game second. This is a practice tool. It does not police shortcuts or adjust for lag. Leaving the start early, teleporting or losing the measurement cancels the attempt. Finish within the original one-minute measurement window. Use **`/lv measure time stop`** to cancel without losing your marks.

**Run a friend's course.** Have them mark the course and use `/lv measure share`. Stand on the start, aim at your friend within five blocks and run **`/lv measure view time`**. You can look away and run as far as the course takes you. To try again, aim back at your friend at the start and click **Again**.

Each runner gets their own countdown and private time. Your markers stay intact. Both players must stay visible to each other in the same world with activity hints enabled. If the builder stops sharing, replaces the course or leaves, the guest run ends.

For a round trip on a shared course use `/lv measure view lap`. To race together out and back, the builder starts `/lv measure group lap`. Everyone joins with the usual `/lv measure view group` and follows the same route.

**Start together.** After `/lv measure share`, stand in the aqua square and use **`/lv measure group`** for a 15-second countdown. Friends stand in the same square, aim at you and use **`/lv measure view group`** or click **Join group** in `/lv measure view`. Join with at least three seconds left. Everyone gets **Go!** on the same server tick and a private time.

Each runner can stop with `/lv measure time stop` or make a false start independently. If the builder stops running, friends who already joined can continue while sharing stays on. Stopping the share cancels guest runs. To run together again, the builder starts a fresh group countdown on the same course before it expires.

**Compare finishes.** After running the same shared course, aim at each other within five blocks and both click **Compare** or run `/lv measure compare` within 15 seconds of one another. Each player sees both latest finish times and the gap from their perspective. For laps or courses with checkpoints, hover over **Copy gaps** for your cumulative times and the difference at each stop. A minus means you were ahead.

Only the two runners see a comparison. The first choice sends no invitation. Cancel with `/lv measure compare stop`. Both finishes must be from the same uninterrupted share and the same route type (one way or lap). Starting another run clears your previous comparison. The course still expires one minute after marking it.

### Share a measurement

After marking both corners, use **`/lv measure share`**. Other players within five blocks can aim at you and run **`/lv measure view`**. You must both be visible to each other with activity hints enabled.

Try a glow ink sac in your offhand to see the outline, then switch to stone and click **Refresh** while aiming at the builder. You'll see how much stone **you** would need. For plans with shopping lists, click **Supplies**, use `/lv measure view list` or include packed items with `/lv measure view packed`. Keep aiming at the builder when refreshing. The builder's inventory stays private. Viewing leaves your own results and first corner intact.

**Ask for the parts without sharing the layout.** Mark a route, hold string with an offhand minecart and use `/lv measure` to check the list. Aim at one helper within five blocks and run **`/lv measure request`**. They can aim back and use `/lv present check`, take a supply note or offer a stack. They get the full material goals. Your marks, checkpoints and stock stay private.

This works with plans that have **Copy list**. Hold string or a visible sample block in your main hand with the same planning tool in your offhand. For a roof, hold stairs or a slab with offhand string. Keep both items in hand. The list is fixed for up to 20 seconds and replaces your previous presentation. Use `/lv present stop` to end it early. This requires both measurement sharing and item presentations.

**To see a shared outline without opening chat**, hold a glow ink sac in your main hand and paper in your offhand. Aim at the builder and press sneak. Look for **Shared** above your hotbar.

Click **Stop** or run **`/lv measure stop`** to keep your result and end access. Each new measurement starts private. Sharing ends when the result clears or its original minute runs out. A server can disable these commands with `measurement-sharing: false`.

## Check the lighting

Hold a **regular, soul or copper torch** in your main hand, aim at a floor, wall or ceiling within six blocks and **press sneak**. The reading samples the space just outside the surface. It works on slabs too. You keep the torch.

**Light now** is the current light level out of 15. **Block** shows light from nearby sources and **Sky** shows raw skylight, which can stay high after dark. These values describe the lighting only. Mob spawning also depends on other conditions.

Only you see the reading. It requires `world-displays` and respects `/lumiview hide activity`. Set `light-readings: false` to turn it off. A redstone torch still inspects circuits.

**Plan lighting before placing torches.** [Measure](#measure-a-build) opposite corners of a level floor with string in your main hand and a regular, soul or copper torch in your offhand. Orange dots mark the suggested torch positions. Count from the west and north edges starting at 1. Spacing is the distance from one torch to the next. A 13 × 13 floor takes one regular torch in the middle or two soul torches.

The plan uses a rectangular grid that keeps block light at least 1 in the air immediately above an open floor. Walls, obstacles, other lights and terrain are ignored. Check actual light with a torch in your main hand after building. The plan uses `block-measurements`.

**Switch torches and click Refresh** on `/lv measure` to compare layouts or **Copy list** for the full quantity. If a layout needs more than 64 torches, walk and refresh to see up to eight nearby rows and columns at a time.

## Spyglass markers

Look through a spyglass and **press sneak while zoomed in** to mark a visible block face up to 64 blocks away. Lower the spyglass and walk toward the marker. The distance updates in whole blocks, measured from your eyes to the point you aimed at. Only you see it.

Mark another spot to replace it. Mark empty sky or run `/lumiview pin clear` to clear it. The marker disappears within two blocks of the point or after 30 seconds. It never loads distant chunks. Use `/lumiview hide activity` to hide it or set `spyglass-pins: false` to disable it server-wide. This feature requires `world-displays`.

**Name a destination.** Rename a name tag to “North gate” on an anvil. Put it in your offhand, zoom with a spyglass and press sneak. The label appears above the distance and on your compass reading. The tag stays in your hand. A player who copies a shared marker gets its label too. Only the first 24 characters of visible plain text are used.

Run **`/lumiview pin status`** to see your marker’s label, remaining time and whether it’s private, shared or copied. The last line gives the compass bearing, horizontal distance and height difference from your feet to the marked block. Click **Refresh** as you walk. This private check works with sharing disabled and keeps the original timer.

To lead a friend to the same spot, run **`/lumiview pin share`**. Your friend can aim at you from within five blocks and run **`/lumiview pin copy`**. Both players must be visible to each other, have activity hints enabled and have the destination chunk in view distance. A successful copy replaces your friend's marker with a private distance reading that expires on the original timer.

Your friend can also **hold a spyglass in the main hand and paper in the offhand**, aim at you within five blocks and press sneak **without zooming**. “Marker copied” confirms the handoff. Both items stay in hand. This uses the same permission as the command and leaves their current marker alone if you haven't shared one. Zooming still marks a fresh point.

Click **Stop** or run `/lumiview pin stop` to prevent new copies. Existing copies last until cleared or expired and cannot be shared again. Each new marker starts private. Set `pin-sharing: false` to keep markers personal server-wide.

## Check a rocket before flight

**Plan a batch at a crafting table.** Hold gunpowder with paper in your offhand. Aim at the table and press sneak to compare flight levels. Each row starts with the same loose supplies. With **five paper and eight gunpowder**, choose 15 flight 1 rockets, 12 flight 2 rockets or six flight 3 rockets.

The standard recipe uses one paper and one to three gunpowder in separate slots for three rockets. Leave out the stars for gliding. The estimate skips hidden stacks and packed ingredients and makes nothing. Custom recipes can change the result.

Hold a **firework rocket** with **paper in your offhand**. Aim at a nearby surface and press sneak without clicking. The private label shows the flight level, number of matching rockets in your hotbar and inventory, and the fuse range at 20 ticks per second. A flight 1 rocket normally lasts 1.05–1.60 seconds. Collisions and server adjustments can change the timing.

Look for **No explosive stars** before boosting with elytra. Rockets with stars can hurt you. A red warning counts all the stars and shows the first three designs. Try a **firework star** on its own to compare its shape, trail, flicker and colors. The arrow shows the fade colors. Each palette shows up to eight swatches.

**Check elytra before takeoff.** Wear them while checking a rocket, or hold them in your main hand with paper in the offhand. Aim at a surface and press sneak to see remaining durability and base glide time. Fresh elytra give **7m 11s** at one point per second. Gliding stops with one point left, so look for **Repair before flight**. The estimate assumes continuous flight from takeoff at 20 ticks per second. Unbreaking, repairs and other damage can change it. Hidden or unbreakable gear gives no estimate.

The check leaves both items in hand, skips hidden firework details and never launches a rocket. Set `firework-readings: false` to turn it off. It also requires `world-displays`.

## Plan arrow supplies

**Plan ordinary arrows.** Hold flint with a feather in your offhand, aim at a crafting table and press sneak. The preview checks matching loose flint and feathers plus plain sticks. Stack flint, a stick and a feather vertically in that order. Three of each make 12 arrows.

**Plan spectral arrows.** Try glowstone dust with an ordinary arrow in your offhand. Place the arrow in the center with dust above, below and on either side. Eight matching dust and two arrows make four spectral arrows. Both plans count stacks matching your samples and leave named sticks out of the total.

## Preview tipped arrows

Hold a **lingering potion with ordinary arrows in your offhand**, aim at a crafting table and press sneak. Check the listed effects and durations on the arrows before you commit the potion. Try one arrow, then bring seven more. Only arrows matching your offhand stack count toward the eight around the potion.

LumiView checks the recipe in your world and respects limited crafting. It skips hidden ingredients and unsupported recipes. It never opens the table or consumes supplies. This uses `projectile-readings` and `world-displays`.

## Reaction practice

**Test your timing.** Hold a blaze rod with a clock in your offhand. Aim at a target block within five blocks, tap sneak and release it. Wait two to five seconds for **Go!**, then tap sneak again within five seconds. Once the round starts, you can look away from the target. Tapping early ends the round. Switch tools to cancel.

**Reaction · 6t · Best 4t** means six server ticks this time and four for your best. At 20 ticks per second, six ticks is about 0.3 seconds. The measurement includes network delay. Your best clears on death, leaving the world, logging out or hiding activity. Stay visible with activity on. This requires `world-displays` and `hand-games`.

**Race a friend.** Both players need a blaze rod and an offhand clock. Stand within five blocks, aim at each other and tap sneak within 15 seconds. Release sneak, wait for **Go!** and tap again. The earlier response wins. Two taps on the same server tick tie. After both tap or five seconds pass, you each see both times with your own first. A missing tap loses to any valid one. A match leaves solo bests unchanged.

No invitation appears before both players choose one another. Tap sneak while looking away to clear a pending choice. Once paired, keep both tools visible and stay within six blocks. Tapping early, leaving or switching tools ends the round for both.

## Rock, paper, shears

**Decide who goes first.** Stand within five blocks of each other. Each player runs `/lv play`, aims at the other and clicks **Rock**, **Paper** or **Shears** in chat. You can also use `/lv play rock`, `/lv play paper` or `/lv play shears` directly. You need no items.

The first pick stays open for 15 seconds. LumiView sends no invitation and only shows the choices to the two players once both have picked each other. Rock beats shears, shears beat paper and paper beats rock. A tie ends the round too. Start another round with a fresh pair of choices.

Run `/lv play` to check your own pick and time left. Pick again to replace it or use `/lv play stop` to cancel. Like other commands, picks may be logged by the server. Both players must be visible and have activity labels on. Leaving the world, dying or hiding activity cancels pending choices. Set `hand-games: false` to disable this game. It also needs `world-displays`.

**Play first to two.** Both players click **First to 2** or run `/lv play match`. Aim at each other and pick a move. You can also use `/lv play match rock`, `paper` or `shears`. Matching modes are required before either pick is revealed. Click a fresh move below each result. Ties give no points. First to win two rounds wins the match. **Rematch** opens a new menu with no move selected. **Again** does the same for single rounds.

Each pick lasts 15 seconds. Your score lasts up to one minute between rounds. Use `/lv play` to check it or `/lv play stop` to end the match. Picking a different opponent or switching to a single round ends your previous match.

## Target practice

Shoot a target block or throw a snowball at it. Only the shooter sees the score in the action bar. Try hitting a corner, then the center for a **Bullseye · 15/15**. Back up and try to repeat it at a longer range.

Keep a **Book and Quill in your offhand** for five hits in one minute. The action bar counts hits across targets. Misses don’t count. On the fifth hit your private chat shows the scores in order and a total out of 75. Use **[Copy score]** to paste a card into your book. LumiView leaves the book unchanged.

The next hit starts a new card. A hit without a visible offhand Book and Quill, hiding activity, dying, changing worlds or leaving clears any unfinished card.

**Play a target match with a friend.** Stand within five blocks of each other, each holding a target block in your main hand. Aim at each other and tap sneak within 15 seconds of one another. The first player gets a private reminder. The match starts only when the other player returns the gesture.

Switch to bows, snowballs or another projectile. Hit any target block five times within the minute. Your action bar tracks your score. Once you finish, extra hits leave your match total unchanged. When both players finish, you each see the result with your own score first. Misses do not count. Agree on a shooting line and equipment before you start.

**Check between shots.** Hold a clock in your main hand and press sneak. A target block in your offhand shows your own match score and time left, or how long your invitation has left. A Book and Quill in your offhand shows your solo scorecard instead. Neither check extends the timer or tells the other player anything.

Tap sneak with a target block to cancel. You can clear a pending choice by doing this while looking away. The match ends without a result if time runs out or a player dies, leaves, changes worlds or hides activity. Players must stay visible to one another for their hits to count. Your offhand book can still record a separate private scorecard.

The score comes from each accepted hit, even when the previous hit is still powering the block. Range is the straight line from the projectile’s recorded origin to the block center, when both are available in the same world. The target chunk must still be visible to you. Disable the readout with `/lv hide activity` or `projectile-readings: false`. It requires `world-displays`.

## Check a crossbow

Hold a **crossbow with paper in your offhand** and press sneak without clicking. Read the number of shots, the first listed effect of a tipped arrow or the star count per rocket. For example, **Loaded × 3 · Rocket · 2 stars each** means three explosive rockets are ready. Nothing fires.

With a **bow or unloaded crossbow** and the same paper, check the next arrow stack and slot. Move a spectral arrow ahead of ordinary arrows on the hotbar and try again. A rocket needs to be in the offhand to take priority when loading a crossbow. Creative players with no arrows see **Creative arrow**.

This follows the server’s arrow tag and usual slot order. Another plugin can change selection when you shoot. The preview skips hidden charges and unsupported loads. Mixed descriptions give a generic warning. Disable it with `projectile-readings: false` or `/lv hide activity`. It requires `world-displays`.

## Check a trident

Hold a **trident with paper in your offhand** and press sneak without clicking. No target is needed. Try Riptide on dry land, then in water or rain. Your action bar switches from **Need water or rain** to **Spin ready**. With an ordinary throw, check for **No Loyalty** before you have to retrieve the trident yourself.

**Check Channeling.** Swap the paper for a lightning rod in your offhand. Aim at a placed lightning rod within six blocks and press sneak. A throwable Channeling trident shows the world storm and whether the rod gets full skylight. Try a solid roof over the rod. Ordinary rain is insufficient. This checks the current conditions without throwing anything. Allow time for a storm to reach full strength, and account for custom enchantment rules.

The preview checks the last point of durability and the held item’s cooldown first. It skips hidden details. It assumes standard enchantment behavior and leaves the trident in your hand. Disable it with `projectile-readings: false` or `/lv hide activity`. It requires `world-displays`.

## Pocket moon calendar

Hold a **plain book in your main hand and a clock in your offhand**. Aim at a surface within six blocks and press sneak without clicking. A private reading shows the current world time, moon phase and number of in-game days until the next full moon. Neither item changes.

The forecast assumes the standard eight-day cycle. At a full moon it counts eight days to the next one. Custom timelines can differ. Fixed-time worlds and worlds without skylight give no reading. Use `/lumiview hide activity` or set `moon-calendar: false` to disable it. This requires `world-displays`.

## Weather clock

Hold a **lightning rod with a clock in your offhand**. Aim at a surface within six blocks and press sneak. Waxed and oxidized rods work too. The private reading shows the world's weather and an estimate of the next change. During rain or snow, you can see whether thunder is due to start or end before the sky clears.

The times use server ticks. Sleeping, commands and plugins can change them. A clear override shows its remaining duration, and a paused weather cycle has no countdown. Your biome, shelter and personal weather settings can change what you see locally. The reading requires a world with weather and visible activity hints. Set `weather-clock: false` to disable it.

## Compass readings

**Aim at a surface within six blocks and press sneak** with a recovery compass or a compass bound to a lodestone in your main hand. Only you see the reading. A recovery compass uses your last death. A lodestone compass uses its bound point. The bearing is measured from your feet, even when you aim at a wall.

With an **ordinary compass**, the same gesture points to the block you marked with your spyglass or copied from another player. This works only while your marker is active and leaves the compass needle alone.

**Get live directions.** Hold a recovery compass or lodestone compass with a feather in your offhand. Tap sneak to see turns, distance and height above your hotbar for 30 seconds. With an ordinary compass, this follows your active spyglass marker. You can start while looking at the sky.

Turn until you see **Ahead**. The guide updates twice a second while you hold both items. Tap sneak again to stop. It also stops when you arrive, the destination changes, the signal disappears or a time trial starts. It leaves the needle alone and never loads the destination.

**Put paper in your offhand with an ordinary compass** to find your saved respawn point. This works without a spyglass. It shows the position you set, even if the bed or anchor has since been destroyed or blocked. It does not check whether you can still respawn there. If you have no personal spawn in this world, you get **No signal here**. Remove the paper to resume checking an active marker.

**Aim at either half of a bed or at a respawn anchor** with the same compass and paper. Press sneak to check whether the saved position matches it. Look for **This bed**, **This anchor** or **Elsewhere** above the bearing. Checking does not set your spawn, use the bed or spend a charge.

For example, **NE · 25 blocks · 6 below** means travel about 25 blocks northeast and descend six blocks. A destination in another loaded world or a missing death point gives **No signal here**. This never loads the destination or checks for surviving drops. A concealed compass, a hidden or untracked target, or a lodestone without a loaded world gives no reading. Use `/lumiview hide activity` or set `compass-readings: false` to turn it off. This feature requires `world-displays`.

### Keep a waypoint book

1. Start the first line of a **book and quill** page with `@120 65 -90 Camp`. Use your own X, Y and Z block coordinates. The name is optional. Leave the book unsigned.
2. Hold the book with **one feather in your offhand** and tap sneak. Follow the turns above your hotbar for up to 30 seconds. Tap again to stop.
3. Add a second destination on page two. Switch to **two feathers** and tap again. You can use up to 64 pages this way.

**Walk a route.** Use **leads** in place of feathers and tap sneak. The number of leads picks your starting page. Walk within one block horizontally on each axis and two vertically to move to the next waypoint. Keep the same tools in hand. The tour ends at the first missing or unusable waypoint or after page 64. Tap again to stop. Teleporting cancels the tour. Each leg allows two minutes. To resume on page three, hold three leads and tap again.

**Copy a waypoint.** With a book and quill in your main hand, put an ink sac in your offhand and tap sneak. Hover over **Copy waypoint** to check the block at your feet, then click and paste on the first line of a page. You can add a name after the coordinates.

**Remember a death.** Hold a **recovery compass in your main hand** with the book and quill in your offhand. Aim at a nearby surface and tap sneak. Click **Copy waypoint** and paste it into your book before you die again. This saves the block of your last death in this world. It doesn’t check for items or load the area.

**Save a distant landmark.** Mark a spot with a spyglass, optionally using a renamed name tag. Then hold your book and quill with the spyglass in your offhand. Tap sneak and click **Copy waypoint** before your marker expires. The note uses the marked block and its label. You can save your own markers only.

Waypoints always refer to the world you’re in. The guide uses only the current page’s first line with your text filtering applied. It won’t lead outside build height, the world border or your personal border. The notes stay in the book. Anyone you give it to can read them. The guide requires `compass-readings`, visible activity hints and reduced debug information switched off.

## Plan a map wall

Hold an **empty map in your main hand**, leave your offhand empty, aim at any nearby surface and press sneak. The private reading shows the size and center of the map you'd open where you're standing. The four numbers tell you how many blocks to walk north, east, south or west to start a different map.

For example, from X 0, Z 0, walk 64 blocks east or 65 west for an adjacent base map. Preview again before using the next empty map. The center should change by 128 along that axis.

**Put paper in your offhand** to plan a zoomed-out wall. One sheet previews level 1 (256 × 256). Four or more preview level 4 (2,048 × 2,048). Use the same scale for each panel. The preview uses vanilla map boundaries, so check that the world border lets you reach the next panel.

**Fill a gap in a map wall.** Hold a filled map with an empty map in your offhand. Face north, east, south or west from the filled panel toward the missing one and tap sneak at a surface. Follow the offsets to the nearest block in the new panel. Face the same direction when refreshing, even if you've walked past the panel. When you see **Open the empty map here**, use it and zoom it out at a cartography table as many times as shown. The preview checks both world and personal borders. A map with a custom center off the standard grid gets a warning.

**Fit a map into an existing wall.** Empty your offhand and aim your filled map at a visible framed map on a vertical wall within six blocks. Tap sneak. Follow the offsets from that frame, looking straight at the wall. An aqua dot marks the planned position if it's visible within eight blocks. If the reference is rotated, turn the newly placed map the indicated number of times to match. The check leaves the frame alone and does not check whether the position is free.

**Hold a filled map in each hand** and press sneak at a surface to arrange them. Keep north at the top. Treat the main-hand map as your starting panel. **Offhand map · 2 right · 1 up** means hang the other map two frames to the right and one frame higher. Swap hands to reverse the directions. The reading also flags duplicate coverage, mismatched scales and edges that won’t line up. Both maps must belong to your current world. Virtual maps, concealed maps and items with destination markers such as explorer maps are skipped.

**Return to the map center.** Hold a filled map with a feather in your offhand and tap sneak. Follow **Left**, **Right** or **Ahead** above the hotbar. You’ll see horizontal distance only. The guide stops at the center, after 30 seconds or when you tap again. It only uses ordinary maps in your current world with an accessible center inside both borders. It skips explorer and treasure maps.

**Hold a filled map with paper in your offhand** to check your position against its edges. Inside the map you’ll see how many blocks it takes to leave in each direction. Outside, follow the offsets to the nearest block covered by the map. For example, **38 west · 31 south** takes you to its northeast corner. The preview shows the map’s saved scale and marks locked maps. The paper count has no effect on a filled map.

The gesture creates no maps and consumes no paper. It requires `world-displays`, `map-planning`, visible activity hints and reduced debug information switched off.

## Plan a beacon

**Hold a beacon, aim at the top of a floor block and press sneak.** A private outline marks the bottom layer centered over that block. The preview chooses the highest tier you can build with the mineral blocks in your inventory and offhand. With fewer than nine it shows how many more you need for tier 1.

**Put 1–4 sheets of paper in your offhand** to choose the tier yourself. Larger stacks select tier 4. A tier 2 pyramid needs 34 blocks in all, with a 5 × 5 base and a 3 × 3 layer above it. A full tier 4 pyramid needs 164.

**Aim at an existing beacon with a base block such as an iron block and press sneak.** The preview outlines the next layer below the pyramid. A tier 2 beacon shows a 7 × 7 layer costing 49 blocks. This uses the tier last reported by the server and prices the entire new layer. It skips locked beacons and never searches underground for missing blocks. Allow the beacon to update after a change and keep its beam path clear.

Mix any materials allowed by the server’s `beacon_base_blocks` tag. The count skips hidden names, worn gear and packed storage. Both previews check build height limits and leave your hands untouched. Requires `world-displays` and `beacon-planning`.

## Build a conduit frame

**Aim at a conduit with prismarine, prismarine bricks, dark prismarine or a sea lantern and press sneak.** Aqua dots mark a horizontal 5 × 5 ring of 16 blocks. Orange dots complete two crossing upright rings. Keep the 3 × 3 × 3 space around the conduit filled with water.

The private reading shows how many blocks Paper counts, the active range and how many more blocks reach the next range. With 16 frame blocks the range is 32. All 42 give a range of 96 and enable hunting. The dots mark the design, including occupied positions, and disappear on a complete frame. If the count stays at zero, check the water first.

The preview uses the server’s `conduit_effect_block` tag. It reads no surrounding blocks or attack target. Requires `world-displays` and `conduit-planning`.

## Plan a Nether portal

**Lay out the obsidian.** With string in your main hand and flint and steel in your offhand, mark the opposite outer corners of a vertical rectangle. Purple dots show the required blocks. Try a frame four blocks wide and five tall. That leaves a 2 × 3 opening and needs ten obsidian, or fourteen with the corners. The preview counts visible obsidian in your inventory. Use `/lv measure` and click **Copy list** for the full cost without corners.

The [measurement](#measure-a-build) accepts outer dimensions 4–23 wide and 5–23 tall. It checks the layout only. Clear the opening yourself. Nothing is placed or lit.

The plan uses the server’s `nether_portal_frame` block tag. If a data pack replaces obsidian, the preview prices one allowed material you can carry. With no usable item, it skips the list. You can check coordinates on any allowed frame block.

Hold **flint and steel**, aim at obsidian or a Nether portal within six blocks and **press sneak without clicking**. Only you see the estimate. Nothing ignites and the tool takes no damage.

**Check your gear before stepping through.** Keep flint and steel in your main hand and put a gold ingot in your offhand. Aim and press sneak again. The extra lines check your four armor slots against the server’s piglin armor tag and show the remaining time on visible Fire Resistance at that moment. With default rules, wearing gold boots counts. Gold trim and spare boots in your hotbar do not. Even with matching armor, brutes and angry piglins can still attack.

The estimate uses the block you aimed at. Overworld X −9, Z 17 gives Nether X −2, Z 2. From the Nether, multiply each coordinate by eight. If the result falls outside the default Overworld border, you get a warning. Existing portals, custom borders and server linking rules can change where a portal leads. LumiView never loads or searches the other world.

The coordinate and gear checks require `world-displays`, standard coordinate scaling in the current Overworld or Nether, and reduced debug information switched off. Use `/lumiview hide activity` or set `portal-estimates: false` to disable these checks. The string layout uses `block-measurements`.

## Fishing

**Cast your line and press sneak while the bobber floats.** Keep the rod in your main hand. A lime square around your bobber means Paper detects open water. Orange means the spot fails the check. Try again farther from shore. You can leave the line out.

The square shows the 5 × 5 footprint. The check also covers the block below the bobber and two blocks above it. Open water is one condition for treasure. The reading describes the current spot and gives no guarantee about your catch.

**Check the wait.** Keep your fishing rod in your main hand and put a clock in your offhand. Press sneak while the bobber floats. **Waiting for fish** shows the base time until the approach starts. **Fish approaching** shows the remaining swim time. Rain can speed up either countdown, and overhead cover can slow it down. **Watch the bobber** means neither timer is active. Wait for the bite cue before reeling in. Put the clock away to check open water again. Servers can disable the timer alone with `fishing-clock: false`.

When a fish bites, **Bite!** appears above your bobber for up to one second. Reeling in or missing the catch clears it early. A successful catch briefly shows the item's name, count for stacks, and any fishing XP at the bobber's last position. Items with hidden tooltips stay private.

Only the angler sees these hints. Use `/lumiview hide activity` to hide them along with other temporary effects. Fishing hints require `world-displays`. Set `fishing-hints: false` to switch them off server-wide.

## Show an item to another player

Hold the item in your main hand and run **`/lumiview present`**. For 20 seconds, people within five blocks can **sneak and aim at you** to see its normal LumiView tooltip. You keep the item. Other players never receive an inventory window or a copy. No one can inspect your hand without that command.

**Show just one player.** Aim at a visible player within five blocks and run **`/lv present private`**. They can sneak and aim back to inspect the item. They receive no chat message. Only that player can read it, even if you turn to face someone else.

You can also ask one person for supplies. Try `/lv present private 64` with a sample, `/lv present private 64 oak_log` with an empty hand or `/lv present private shell` after measuring a room. Only your chosen helper can use the request for shelf and packed supply searches. Check for **Private** in `/lv present status`.

Starting a private presentation ends your previous one, even if you miss. Both players must stay visible to each other with hover labels on. Either player dying, leaving the world or losing sight of the other through server tracking ends the session. The helper can switch slots to look for supplies.

**Compare gear with a friend.** Each hold a single tool, weapon, piece of armor or enchanted book in your main hand. Aim at each other within five blocks and both run `/lv present compare` within 20 seconds. Keep holding the item. Only the two of you see a one-time chat comparison. The top line is yours. A line like **Efficiency · 3 → 5** means yours has level III and theirs has level V. A dash means that enchantment is absent.

The comparison shows visible durability and up to five enchantment differences, with changed curses first in red. For armor in the same slot it also compares the base stats of the two pieces. It omits custom names and lore. Starting a comparison ends your previous presentation. While waiting, your partner gets no tooltip or notification. Use `/lv present status` to check the time or `/lv present stop` to cancel. A regular presentation never accepts a comparison.

**Need supplies?** Hold one oak log and run **`/lumiview present 64`** to ask for a stack. Use any positive whole number up to nine digits. Each viewer sees the amount you asked for and their own count in their hotbar, backpack and offhand. The count includes renamed oak logs and skips stacks with hidden names or tooltips. It turns green when they have enough. The requester never sees anyone’s count. No items move.

**Offer what you can spare.** Hold a matching stack, aim at the requester within five blocks and run **`/lv present offer`**. They can sneak and aim back to see the tooltip and a line like **Offered 12 · Requested 64**. The line turns green if you offer enough. Only the requester can see this offer. They get no message or inventory total. You keep the stack.

If a friend shared a private list, you can offer a stack for any one of its goals. For a list asking for 64 oak logs and 16 iron ingots, offering 20 ingots shows **Offered 20 · Requested 16** in green.

An offer replaces your previous presentation. It ends with the original request, even if the player immediately asks for the same thing again. Either of you can change slots or use `/lv present stop` to end the exchange.

**Take a supply note before leaving.** Hold a book and quill in your main hand, leave the other hand empty, aim at the requester within five blocks and press sneak. A private chat note shows the material, requested amount and your loose count. Click **Copy goal** to copy a shopping list line for the entire request. If you have 12 of the requested 64 oak logs, **Copy missing** gives `?52x =oak_log`. Use the full goal when checking your own inventory again, since the smaller figure already subtracts what you carry.

Only a current request addressed to you or offered publicly works. Showing an item alone gives no note. The gesture leaves the book untouched and copies no player names or item details. It requires `world-displays` and visible activity and hover labels.

**Share page one with one helper.** Write goals like `?64x oak_log` and `?16x iron_ingot` on page one. Aim at your helper within five blocks and run **`/lv present private list`**. Keep holding the book for up to 20 seconds. Hover over **Copy list** in your confirmation to check the exact amounts.

The helper aims back with their own book and quill and an empty offhand, then presses sneak. They can click **Copy list**, paste it into their book and check their own supplies with `/lv present list`. The list uses full goals, even if the builder already has some of the materials. It uses up to 12 shopping entries from page one, even if the page ends in `+page`, and follows the same exact item ID and quantity rules as `/lv present list`. No notes, page text, item tooltips or inventory totals are shared. Editing or putting away the source book ends the offer. Like other supply notes, this needs `world-displays`.

**Ask only for what’s missing.** Hold your shopping list, aim at one helper and run `/lv present private missing`. With a goal of 64 oak logs and 15 loose logs, they can check a request for 49. Add `packed` to count visible supplies inside your boxes and bundles, too. Fully stocked items and later pages stay out of the request.

The helper sees only the item IDs and remaining quantities. If they know the original goals, they may infer how much you have. The amounts stay fixed for 20 seconds while you hold the book. Rerun the command to update them or use `/lv present stop` to end access early.

**Check a request without copying it.** Aim back within five blocks and run **`/lv present check`**. This works for a single request or a private list. You can hold anything. Only you see which goals are ready and how much you still need. **Copy missing** gives you a shopping list of the shortages. Use **`/lv present check packed`** to include visible supplies one level inside your carried boxes and bundles. The check needs visible hover and activity labels and leaves your own presentation running.

**Out of an item?** Empty your main hand and run **`/lv present 64 oak_log`**. Type the first letters of an item ID after the amount and press Tab. Try `/lv present 64 oak_l` for `oak_log`. Use the exact ID with or without `minecraft:`. Spaces work too, as in `/lv present 32 light blue wool`. Helpers see **Looking for**, the material, your requested quantity and their own count. The request lasts 20 seconds. Changing slots or filling your hand ends it. You can stop it yourself with `/lv present stop`.

**Draft requests from a shopping list.** Hold a book and quill with lines such as `?64x oak_log` and `?16x iron_ingot` on page one and run `/lv present list`. Only you see the results. With 12 oak logs in storage and three in your offhand, the oak row offers a request for 49.

1. Check the missing amounts and put the book away. Select an empty hotbar slot.
2. Choose **Nearby** to ask everyone in range. To ask one person, aim at them before opening chat and choose **Private**. Both buttons put a draft in your chat box.
3. Review the command and send it when ready. For example, **Private** prepares `/lv present private 49 oak_log`. The game checks who you’re aiming at when you send it. Rerun the list after your supplies change.

**Click Copy missing** to copy all the shortages together. With 15 of the 64 logs and all the iron, you get `?49x =oak_log`. Paste that into a separate book and use `/lv present private list` to give one helper just the remaining goals. The original book stays unchanged. The button disappears when everything is ready.

The plan uses the first quantity for each exact item ID among your [shopping list entries](#search-with-a-shopping-list). Partial names and ordinary notes stay out of the draft. It counts visible loose items by material, including renamed stacks and your offhand. It skips the book itself, packed contents and armor. Drafting leaves any active presentation alone.

**Count packed stock too.** Use `/lv present list packed` with the same book. If a goal needs 64 logs and you have 12 loose plus 52 in a shulker box, that row reads **Ready**. The check includes a bundle or box in your offhand. It looks one level deep and skips locked containers, concealed items and unopened loot. This option uses [carried storage](#check-a-packed-box-or-bundle) and requires activity labels to be visible.

**Request the blocks missing from a build.** Within one minute of [measuring two corners](#measure-a-build), hold a sample block in your **main hand**. Use **`/lumiview present fill`** for the whole selection, **`/lumiview present shell`** for a hollow box, **`/lumiview present frame`** for its twelve edges or **`/lumiview present border`** for the rim of a flat wall or floor. Shell, frame and border work where the measurement shows a separate cost.

For example, the border of a 5 × 4 floor needs 14 blocks. If you carry 12 matching blocks including the sample, the request is for two. The calculation uses the same matching items as the measurement. Helpers see the offered tooltip and missing quantity for 20 seconds. Your corners and inventory stay private. Run the command again to recalculate. No request starts if you already have enough.

**Helping with a request?** Aim at the person asking from within five blocks. Run **`/lumiview locate request`** for directions to up to three matching [shelf previews](#find-a-matching-shelf). Or sneak while aiming at them with an **empty main hand** and a **compass in your offhand**. Matching slots sparkle for you. The search checks the exact material, including renamed stacks. A stripped oak log won't match an oak log. When someone shares a private list with you, the same controls find any of the exact materials from the shared page. The shelf finder needs `shelves` and `shelf-finder` enabled. The requester gets no shelf or location information.

**Check your packed supplies for a request.** Empty your main hand, aim at the requester and run `/lv locate packed`. If they ask for 64 logs and you have 12 loose plus 52 in a bundle, you'll see **Loose 12 · Packed 52 · Ready** and the bundle's slot. For a private list, you get the boxes and bundles holding any of the shared materials, with a combined count per slot. Use `/lv present check packed` for the separate shortages. Only you see this. It uses [carried storage](#check-a-packed-box-or-bundle) and works with shelves disabled.

Click **Status** or run **`/lv present status`** to check your hotbar slot, material, stack size, requested quantity and time left. Only you get this summary. **Refresh** checks the original timer without extending it.

Click **Stop**, run `/lumiview present stop`, or change hotbar slots to end it early. Changing the item or its count, becoming invisible, dying, changing worlds, disconnecting or hiding hover labels also ends it. Walls block the reading. Items with hidden tooltips are ineligible. Both players need `hover` enabled. Set `item-presentations: false` to disable this interaction independently of other hover labels.

## Hover labels

Set `hover-labels: false` and restart to turn off hover tooltips and item presentations server-wide. The shelf finder has a separate `shelf-finder` switch. Players can use `/lumiview hide hover` to hide both tooltips and finder sparkles for themselves.

Aim at one of the six slots on the front of a **chiseled bookshelf** to read the book’s tooltip. Looking at a book leaves it in place and preserves the shelf’s comparator output.

For a public library, set `bookshelf-index: true` and restart. **Hold paper, aim at the front of a chiseled bookshelf within six blocks and press sneak** to see titles by slot for five seconds. Empty slots and concealed books are skipped. The index respects text filtering and leaves the comparator alone. It is private, requires `world-displays` and works independently of hover labels, linked shelves, tabletop displays and page reading. Leave it off for private collections.

For a public library, enable `read-chiseled-books: true` and restart. With a feather in your main hand and your offhand empty, **sneak-right-click the front of a signed book** within five blocks to open a copy. The book stays on the shelf, and its comparator output stays unchanged. Ordinary clicks still take books. This option is independent of placed piles and container previews.

To put a readable guide on a wall, enable `read-framed-books: true` and restart. Put a signed book in a visible item frame or glow item frame. Use the same feather gesture to open it without rotating it. An ordinary click still turns it. This works independently of hover labels.

All three reading options default to off. Only enable them for public collections. They skip books with hidden tooltips, concealed names or hidden book content.

Aim your crosshair at an item in a shelf or at a placed item from up to five blocks away to see a floating tooltip. Shelf labels follow the individual slot, including real stored items and container preview items. Names, enchantments, lore, and potion effects use the normal item tooltip, capped at six lines with an ellipsis for longer descriptions.

Damaged gear also shows its remaining and maximum durability in your client’s language. This works on shelves, placed tools, item frames and armor stands. Unbreakable items and items that hide damage skip the durability line.

Set `shelf-stock-counts: true` in `plugins/LumiView/config.yml` and restart to add a stored count to container preview tooltips. This is off by default because anyone who can see the preview can read the total. Counts include all matching stacks across both halves of a double chest. The total follows the same name, enchantment, and metadata rules as the preview. Real items on a shelf keep their own tooltip without a container total.

Each hologram is visible only to the player looking at it. Looking away, targeting an empty slot, moving out of range, or disconnecting removes it. Walls block targeting, and locked/unopened-loot containers cannot expose items through hover labels. Labels update as displayed items change.

**Sneak while aiming at an item frame or glow item frame** to read its item tooltip without rotating the item. Release sneak to dismiss it. This works on walls, floors and ceilings, even with `placed-items` disabled. Invisible frames and items with hidden tooltips stay private.

**Make a wall clock** by putting a clock in an item frame. Sneak and aim at it to see the current world time and moon phase. The time ticks forward while you watch. This also works when inspecting a clock on a shelf. Fixed-time dimensions such as the Nether and the End keep the ordinary tooltip.

**Sneak and aim at an armor stand’s gear** to inspect the helmet, chestplate, leggings or boots without swapping anything. Aim at an empty spot to inspect a held item on a stand with arms. The main hand takes priority. Only you see the tooltip. Invisible stands, markers and items with hidden tooltips stay private.

## Dropped item labels

Set `dropped-items: false` and restart to turn off dropped-item labels server-wide. Use `/lumiview hide drops` for just your own view.

**Check room before picking up a stack.** Hold a hopper, aim at the dropped item itself within six blocks and press sneak. Your action bar shows how many fit and any pickup delay. With a full inventory and 57 stone in one slot, a drop of 32 matching stone shows **Space for 7/32**. An existing matching offhand stack counts too. An empty offhand stays empty.

**Check a shopping goal before pickup.** Put a book and quill in your offhand with `?80x =stone` on page one. Aim the hopper at the same stack. **Goal 57 → 64/80** means seven fit and you would still need 16. This counts visible loose stone, including renamed stone. It skips the list itself and items packed inside containers. Use an exact item ID with a quantity. This hint requires `carried-storage`.

**Keep the book in your offhand while collecting.** You can switch the hopper for a pickaxe or use an empty hand. When a pickup brings your loose supplies up to a page-one target, look for **Goal met · stone 80/80**. The private message checks your inventory on the next tick. It groups simultaneous goals and stays quiet for excess items. Lower your count below the target to use it again.

**Find a place to pack a drop.** Hold the hopper with a regular chest in your offhand and press sneak at the item. Private chat lists up to five carried bundles or shulker boxes with room, starting with the closest fit for the whole drop. The action bar still shows what you can pick up directly. This uses the same limits as [`/lv locate room`](#check-a-packed-box-or-bundle) and requires `carried-storage` and `lumiview.toggle`.

**Check a container too.** Keep a single bundle or shulker box in your offhand when you check a drop. A bundle with 56 ordinary stone has room for eight more. Aim at 32 stone and look for **Bundle fits 8/32**. Pickup still goes to your inventory. Move items into the container yourself. This extra hint needs `carried-storage` and only appears for known positive space. It skips nested containers, locks, hidden contents and special bundle weights.

This checks your current inventory and the drop's pickup rules. Other plugins may still prevent pickup. It leaves the item on the ground and requires `world-displays`, visible activity hints and visible drop labels.

Dropped items show a small floating item name and stack count to viewers within 16 blocks. Labels follow moving items and refresh as stacks merge or are partly collected. Custom item names and translated vanilla names are preserved. Existing drops are found on startup and when their chunks load.

The countdown estimates time left using the standard 6,000-tick lifetime. Set `dropped-item-timer-window-seconds` in `plugins/LumiView/config.yml` and restart to change when it appears. A negative value (default `-1`) shows the full countdown. Use `30` for just the final 30 seconds or `0` to keep only names and counts. This setting leaves actual item lifetimes unchanged. Unlimited and non-aging drops never show a countdown.

While LumiView tracks a drop, a merge uses the younger stack’s remaining time and a cancelled despawn restarts the estimate. Reloading a chunk or restarting the server clears these adjustments.

**Match a custom server lifetime.** Paper does not expose an individual drop’s despawn rate through the item API. If you have changed the rate, set `dropped-item-lifetimes` in LumiView’s config to match and restart. Use ticks here, with 20 ticks per game second. Zero hides the timer for that item while keeping its name. This example uses five minutes for most items, one minute for cobblestone and three minutes in the Nether. Nether cobblestone still uses one minute, and netherrack in the Nether has no timer.

```yaml
dropped-item-lifetimes:
  default: 6000
  items:
    cobblestone: 1200
  worlds:
    "minecraft:the_nether":
      default: 3600
      items:
        netherrack: 0
```

World item settings take priority, followed by global item settings, the world default and the global default. Use world keys and exact item IDs. Unknown items, invalid keys and non-integer or negative rates are ignored. These estimates leave actual despawn behavior unchanged.

Labels appear only to players who can see the dropped item, are occluded by blocks, and disappear on pickup, despawn, chunk unload, or plugin disable. Labels pause while a drop is invisible or carries a passenger. The actual dropped stack, riders and entity name are unchanged.

Drop, fishing and hover labels skip concealed names and use filtered book titles when available. A book's visible author and edition stay on the hover tooltip.

## Check wax and oxidation

Hold **honeycomb** in your main hand, aim within six blocks and **press sneak without clicking**. Copper blocks, lightning rods, statues and live copper golems show their oxidation stage and whether they're waxed. Signs and hanging signs show just the wax status. You keep the honeycomb. Nothing is waxed, edited or opened.

Only you see the reading. It respects `/lumiview hide activity` and requires `world-displays`. Set `wax-inspection: false` to disable it.

## Copper golem sorting

Hold a **copper ingot**, aim within six blocks and **press sneak without clicking**. Point at a copper golem to see what it’s doing and the type and count of its visible load. Hold a sample in your offhand to compare materials. A renamed stone still matches stone for choosing a chest, though the two stacks may need separate slots.

Point at a chest instead to check its role without opening it. Golems normally pick up at most 16 items from a copper chest per trip. Regular and trapped chests can receive items if empty or already holding the same material. Access, space and server rules still matter. The private check requires `world-displays` and `golem-sorting` and respects `/lv hide activity`.

**Check the pickup queue.** Put a copper ingot in your offhand and close a copper chest you opened nearby. Your action bar shows the first occupied slot, the next load and the number of loads remaining including that one. Golems take from one slot per trip, so two stacks of eight take two trips. Slot numbers start at one and follow the order in the open menu.

**Test a delivery.** Keep the ingot in your offhand and put a sample stack in your main hand. Close a regular or trapped chest to test one load of up to 16 from that stack. Check how much would fit and which slot would receive items first. A golem combines compatible stacks as it goes and puts the remainder in the first empty slot. Try a chest full of renamed stone with a sample of ordinary stone. The material matches, but the stacks need separate slots.

These checks are snapshots. Other golems, hoppers and players can change the contents. Locked, remote and virtual inventories are skipped. A concealed stack hides the pickup total and, if first in line, the next pickup. Delivery previews skip concealed stacks and samples, and transfers that would exceed a custom chest stack limit.

## Armor designs

**Hold a brush, aim at a visible armor stand within six blocks and press sneak.** A private list shows each decorated piece from head to feet. Trim patterns and materials use their in-game names. Dyed pieces show a color swatch and the exact hex color, including leading zeros.

To check a piece before displaying it, **hold it in your main hand with the brush in your offhand**. Aim at a nearby surface and press sneak. Try dyed leather boots, trimmed diamond armor or dyed wolf armor. Neither gesture changes equipment or uses brush durability.

Plain pieces, concealed names and hidden tooltips are skipped. Trim and dye visibility are respected separately. The readings require `world-displays` and `armor-designs` and respect `/lumiview hide activity`.

**Try a dye before crafting.** Put leather armor, leather horse armor or wolf armor in your offhand. Hold dye in your main hand, aim at a crafting table and press sneak. Switch hotbar slots to compare colors. Undyed pieces take the dye color directly.

For already dyed gear the reading compares the current color with one dye and up to eight of the same dye, based on the amount in your hand. To reproduce the mix, place one dye in each of that many separate slots alongside the armor. A stack in a single slot contributes just one dye. The preview uses vanilla crafting rules and consumes nothing.

**Take a dye recipe with you.** Pack a bundle with one to eight dyes and nothing else, or [pack a tabletop dye palette](#tabletop-dye-palettes). Hold the bundle in your main hand with dyeable armor in your offhand. Aim at any nearby surface and press sneak. Each dye in the bundle counts as a separate crafting slot, so a stack of three whites and one blue previews four slots plus the armor. The bundle stays packed.

The preview skips concealed ingredients, locked or hidden bundles and recipes that exceed eight dyes. It requires `carried-storage` and `armor-designs`. Tabletop palettes still hold up to four pieces.

## Copy a smithing template

**Hold a trim or netherite upgrade template, aim at a crafting table within six blocks and press sneak.** The preview shows what goes in the center, how many diamonds you need and what you're missing. One craft takes a template in the top middle, the center ingredient and seven diamonds. It gives you two templates.

**Use one paper in your offhand per extra copy.** Starting with one Bolt template, hold three paper to plan enough trims for a full set of armor. You'll need 21 diamonds and three copper blocks. Regular and waxed copper blocks both count. Reuse one template each time you craft.

**To check a template on display**, hold a crafting table in your main hand. Aim at the template on a tabletop or in a visible item frame and press sneak. The same paper counts work here. The template stays where it is. You'll still need a template to craft with.

The preview checks the server's current recipe and counts visible materials in your hotbar, inventory and offhand. It consumes nothing. Missing recipes, incompatible grids and recipes you haven't learned when limited crafting is enabled are skipped. The reading requires `world-displays` and `template-copies` and respects `/lv hide activity`.

## Banner patterns

**Aim at a standing or wall banner with a brush in your main hand and press sneak** within six blocks. A private reading shows the base color and numbers the pattern layers in loom order. The colors and patterns use your client's language. Designs with more than six layers show the first six and a count of the rest.

The banner stays put and the brush takes no damage. Use `/lumiview hide activity` or set `banner-patterns: false` to hide this reading. It requires `world-displays`.

**Save a loom plan.** Keep a book and quill in your offhand when checking a placed banner. Hover over **Layers** in chat to review the design. **Colors** copies a shopping list for one blank banner and one dye per layer. **Patterns** copies a separate list of reusable pattern items, with each item listed only once. A red border and two yellow Creeper charges need one red dye, two yellow dyes and one Creeper pattern.

LumiView checks the server’s free loom patterns and the patterns offered by standard items. It skips the shopping lists if a layer has no known source or the banner exceeds six layers.

**To recreate a decorated shield**, hold it in your main hand with a brush in your offhand. Aim at a nearby surface and press sneak. The first line names the banner to start with. Follow the numbered layers at a loom. This also works on banners in your hand. The design omits custom names and lore, and skips plain shields and hidden patterns.

## Archaeology

**Hold a brush, aim at suspicious sand or gravel within six blocks and press sneak before brushing.** Start brushing as usual. A private label follows the visible dusting stage for up to ten seconds. You can release sneak.

The block looks the same for several strokes, so the label gives a range. It starts at **10 strokes left**, then shows **8–9**, **5–7** and **1–4**. These are successful strokes. If you pause long enough for progress to fade, the estimate goes back up.

Finish the dig, look away or switch tools to clear the hint. Inspecting costs no durability and never reads the hidden item or loot table. Normal brushing still wears the tool. The hint requires `world-displays` and `archaeology-hints` and respects `/lv hide activity`.

## Decorated pots

**Aim at a decorated pot within six blocks and press sneak with a brush in your main hand.** A private five-second recipe shows the top, left, right and bottom slots of the crafting grid. Use bricks for plain sides. The recipe stays the same from every angle. The brush takes no damage and the pot stays closed.

**Keep the design for later.** Put a book and quill in your offhand while checking a placed pot. Hover over **Grid** in your private chat note to see the four slots again. **Copy list** combines repeated pieces. A pot with two Heart sherds and two plain sides gives `?2x =heart_pottery_sherd` and `?2x =brick`. Your book stays unchanged.

To check **before placing a pot**, hold it in your main hand with the brush in your offhand. Aim at a nearby surface and press sneak. This reads only the visible decorations. Hidden designs stay hidden.

After you deposit an item into a pot, a separate hint shows how full it is. Set `pot-recipes: false` or `pot-fill-hints: false` to disable either feature independently. Both require `world-displays` and respect `/lumiview hide activity`.

## Lectern labels

With `world-displays` enabled, a lectern shows the book’s name and reading progress, such as **Journal · p.3/12**. Both signed books and books in progress are supported. If the page count is unavailable, the label shows just the current page beside the name.

The shared label uses a filtered title when available. A fully filtered title falls back to the generic book name. A visible custom name takes priority. Books with concealed names or contents have no lectern label.

**Aim at a lectern with a redstone torch and press sneak** to see the page-turn pulse and comparator output separately. An empty lectern reads 0. A three-page book gives 1, 8 and 15 as you turn its pages. A one-page book gives 15. You can check the signal without opening the book or causing a pulse. This requires `redstone-labels`.

## Inventory activity settings

With [inventory privacy](#personal-visibility) on, opening a workstation shows its preview only to you. Your new inventory click and drag animations also stay private. A preview that's already open updates on the next refresh. If another player opens the same shared storage with privacy off, they can still show its contents. This setting leaves shelf previews, automatic hopper transfers, public displays and deliberate item presentations unchanged.

Ender chest previews are private to the player viewing that inventory, even when two people use the same block. LumiView skips public click animations and transfer labels for Ender chests, player inventories, personal crafting grids and creative inventories.

Workstation previews require a player using the menu to be within 12 blocks and have the block’s chunk in view. A remote opening leaves no preview for players beside the container. If a plugin hides the opener from you, the preview stays hidden until you open that inventory yourself or another visible player opens it.

For a chest boat or storage minecart, you must also be able to see the vehicle. Hiding the vehicle or moving it out of tracking range removes its open inventory preview on the next refresh. Click animations check vehicle visibility again when the move is confirmed.

When several players use independent menus at the same block, each sees only their own preview. For example, two people can craft different recipes at one table. Bystanders see the shared preview again when just one grid remains. Players opening the same ordinary chest still see one shared preview.

With `world-displays` enabled, two settings in `plugins/LumiView/config.yml` control which item movements nearby players can see. Both default to `true` when omitted. Restart the server after editing.

- Set `inventory-animations: false` to hide animations between players and open inventories. You only see another player’s transfers if the server lets you see that player. Number-key and swap-offhand shortcuts show what changed in the targeted public container slot. A rejected swap leaves the slot unchanged and plays no animation.
- Set `transfer-labels: false` to hide item previews for automated transfers such as hoppers. When storage vehicles are involved, you can only see a transfer if you can see the vehicles at both ends.
- Armor stand swaps, equipment placement and retrieval also use `inventory-animations`. Only the player handling the stand sees the animation.

Dragging items across slots in a nearby public container plays one placement animation after the slots update. It counts only the items added to public slots, up to one full stack. Placing items, picking up stacks and shift-clicking show movement after the slot updates. Taking a full recipe result animates immediately because the output can refill with an identical stack. A slot that rejects the item on your cursor stays quiet. Moves confined to your personal inventory stay private.

Hold a bundle on the cursor and left-click a stack in public storage to see the amount that fits move toward you. Right-click an empty slot to unpack the selected stack. The animation uses the change to the public slot. It never looks inside a bundle on the cursor or in storage.

These settings leave workstation previews, dispenser effects, note blocks and other world labels unchanged.

## Take crafting notes

Keep a **book and quill in your offhand**. Fill a crafting table until the output appears. Close it yourself while the result is still showing. Only you receive the note in chat. Hover over **Grid** to see the layout and ingredient key. Click **Copy list** to copy the materials for one batch, then paste onto page one of a book and quill.

Try two rows of oak planks, sticks and oak planks. The note shows three oak fences, four planks and two sticks, even if you filled each slot with a whole stack. The list records material IDs. It leaves out custom names and other details such as potion effects. Reusable ingredients count as one per occupied slot.

**Plan a stonecutter batch.** With the book and quill still in your offhand, put 12 stone into a stonecutter, select stone slabs and close the menu without taking the result. Your private cut list shows **12 stone → 24 stone slabs**. Click **Copy list** to copy the 12 stone for a repeat batch. This assumes one input per cut and uses the output count shown in the menu.

**Compare two pieces of gear.** Hold a tool, weapon, armor piece or enchanted book in each hand. Aim at a smithing table within six blocks and press sneak. Your private preview shows remaining durability and up to five enchantment differences for five seconds. Read the numbers from main hand to offhand. Swap hands to reverse them. You can compare two books or check a book against a tool. This shows their current properties and leaves both items untouched.

**Check a possible upgrade without taking off your armor.** Hold the new armor piece or elytra in your main hand and empty your offhand. Press sneak at the table. **Main** is the piece you’re holding and **Worn** is the one in the matching slot. Empty slots and gear with hidden enchantments give no preview.

Compare pieces for the same slot to see **Armor**, plus **Toughness** and **Knockback resistance** where applicable. With a diamond chestplate in hand and iron on your chest, expect **Armor 8 → 6 · Toughness 2 → 0**. These are the base contributions of each piece, before enchantments. Custom or hidden attribute modifiers skip that line.

**Save a smithing plan.** Keep the book and quill in your offhand. Preview an armor trim or netherite upgrade, then close the smithing table without taking the result. **Copy list** records one template, one piece of gear and one material for that recipe. Your custom names and enchantments stay out of the note.

**Down to your last template?** Choose **Keep template** for a list that also includes seven diamonds and a center block to [duplicate it](#copy-a-smithing-template) before smithing. A diamond trim needs eight diamonds in total. For templates with two center options, hover over the numbered buttons and pick one. These buttons require `template-copies` and an available duplication recipe. You still craft and smith the items yourself.

**Craft to order.** Write `?17x =oak_fence` on page one of your offhand book and quill. Close the table with an oak fence result still showing. Click **Order 17 · 1 spare** to copy a list for six batches, 24 oak planks and 12 sticks. At a stonecutter, try `?25x =stone_slab` to price 13 stone.

The first quantity matching the full result ID on page one sets the total to make. This works for items like sticks too. It counts each occupied recipe slot per batch, leaves your inventory alone and skips orders too large to copy.

**Scale a recipe to your build.** [Measure two corners with string](#measure-a-build) first. Within one minute, take notes on a block recipe at a crafting table or stonecutter. Click **Fill**, **Border**, **Frame** or **Shell** to copy ingredients for that many blocks, rounded up to whole batches. For a 5×5 floor of stone slabs, the stonecutter's **Fill 25** needs 13 stone and leaves one spare slab. **Border 16** needs eight stone. These totals assume one output item per measured position and include supplies you already own. Extremely large lists that exceed nine digits per material are omitted.

The notes leave the book, inputs and crafting behavior unchanged. Empty results, hidden items, remote tables, forced closes and the personal 2×2 grid give no note. This uses `world-displays` and `crafting-notes` and respects `/lv hide activity`. Scaled lists also require `block-measurements`.

## Check an enchanting room

**Hold lapis lazuli, aim at an enchanting table and press sneak.** Green dots mark bookshelves that count. Aqua dots show open spots for more shelves. Orange dots point to blocked gaps next to the table. Try putting a torch in a gap and checking again.

In a standard room, 15 active bookshelves give full power for level 30. Place them two blocks out, level with the table or one block higher. One gap in the middle of a side can serve three shelves. A diagonal gap serves the corner.

LumiView uses the server’s enchantment power tags. It skips positions behind blocked gaps and waits for all nearby chunks to reach your client. No books or menu contents are read. Requires `world-displays` and `enchanting-rooms`.

## Anvil repair estimates

Hold **damaged gear in your main hand and a matching repair material in your offhand**. Aim at an anvil within six blocks and press sneak without clicking. A private three-second estimate shows the durability you could restore, the material needed for a full repair and the amount in your offhand. Try an iron pickaxe and iron ingots. The anvil stays closed and both hands stay unchanged.

To **combine two worn tools**, put one in each hand, aim at an anvil and press sneak. Use the same type of gear in both hands. The main hand goes in the left slot. Two iron pickaxes with 40 and 70 durability left give **140/250** after a 30-point bonus. A capped result shows how much durability would go to waste.

**Check the level cost.** The Survival estimate assumes you keep the name. It includes prior work on both items, plus one level per material actually used or two levels to combine tools. At 40 levels or more it warns **Too expensive**. If the second tool carries enchantments or either item hides its repair cost, you still see durability. Open the anvil to check transfers, renaming and server-specific prices.

The estimates use vanilla durability rules, including each item's custom maximum. Unbreakable gear, hidden tooltips, hidden durability and incompatible materials give no reading. Use `/lumiview hide activity` or set `anvil-estimates: false` to turn them off. This requires `world-displays`.

With `workstations` enabled, an **open anvil** shows nearby viewers the menu’s level cost and how many repair materials it will use. The label says **Too expensive** when the operation reaches the server’s repair limit for the player using the anvil.

**Compare two anvil quotes.** Keep a book and quill in your offhand. Try combining two enchanted books, then close the anvil yourself while the result is still showing. Reverse the books and repeat. Compare the private notes for price, missing levels and up to two visible enchantments, with curses first in red. Hover over **Inputs** to see which book was on the left. **Prior work +7** means the result would contribute seven levels of prior work to its next anvil operation.

**Copy list** copies the base materials the operation would use. A repair using two ingots from a stack of 16 lists just two. Check enchantments separately. The note excludes typed names, hidden prices and empty results. It requires `world-displays`, `crafting-notes` and `anvil-estimates` and respects `/lv hide activity`.

## Grindstone repair estimates

**Hold two worn tools of the same type, aim at a grindstone and press sneak.** With the same iron pickaxes at 40 and 70 durability, the grindstone adds a 12-point bonus for **122/250**. It uses 5% of the higher maximum durability, rounded down. The preview also warns that grinding removes non-curse enchantments. Neither tool changes when you check.

**Check the XP before disenchanting.** Hold one enchanted item or enchanted book in your main hand with a plain book in your offhand. Aim at a grindstone and press sneak. The preview counts enchantments that would be removed and curses that would stay. The plain book is only a control and receives no enchantments.

The range is in XP points. For example, Efficiency II alone gives **6–11 XP** under vanilla rules. The two-tool preview also shows the combined range if either tool is enchanted. Concealed enchantments suppress the XP estimate. Server plugins can change the actual reward.

Requires `world-displays` and `grindstone-estimates`. The anvil setting is independent. Use `/lumiview hide activity` to hide both previews.

## Plan a Mending repair

Hold **Bottles o' Enchanting** in your main hand with one damaged Mending item in your offhand. Aim at a block within six blocks and press sneak without clicking. The private preview gives the XP points needed, a range of bottle counts and the XP range for your held stack. It throws nothing.

An item missing 50 durability needs **25 XP**, or **3–9 bottles**. Green means even the lowest rolls would cover the repair. Yellow means it depends on the rolls. Red means the stack falls short. These estimates use vanilla rules and assume the item gets all the XP. Other damaged Mending gear, missed orbs and custom server rules can change the outcome.

Unbreakable gear and items with hidden durability or enchantments give no reading. Requires `world-displays` and `mending-estimates`. Use `/lv hide activity` to hide the preview.

## Cooking and brewing timers

**Try a mix before brewing.** Hold a water bottle or potion in your main hand and a brewing ingredient in your offhand. Aim at a brewing stand within six blocks and press sneak. Try water and nether wart for Awkward Potion. Combine Swiftness with redstone for a longer effect, glowstone dust for a stronger one or gunpowder for a splash potion. The five-second preview uses only the items in your hands and leaves both untouched.

**Copy a potion recipe.** Hold the finished potion with a book and quill in your offhand. Aim at a brewing stand and press sneak. **Copy steps** puts an ordered recipe on your clipboard, starting with one to three water bottles. **Copy supplies** makes a shopping list for three glass bottles, the ingredients and one blaze powder for fuel. Fill the bottles with water yourself. Strength needs a second powder as an ingredient. Neither button writes into your book.

**Plan a larger brew.** Hold the finished potion with a stack of empty glass bottles in your offhand. Aim at a brewing stand and press sneak. The stack size sets the exact number to make. For ten Strength potions, run four batches of up to three bottles each. **Copy supplies** lists ten bottles, four nether wart and five blaze powder (four for the recipe, one for fuel). **Copy steps** separates the fuel and the steps to repeat. This assumes one empty stand and 20 charges per blaze powder. The preview leaves the stand and both hands untouched.

Try a lingering potion of Invisibility. Brew in this order with nether wart, a golden carrot, a fermented spider eye, gunpowder and dragon’s breath. The note checks one standard route against the server’s current recipes. A missing step or different final potion prevents a note. This also requires `crafting-notes`.

**No standard mix** means the server has no standard recipe ID for that pair. The preview checks all three bottle types and skips hidden details and potions with custom effects. Plugins or data packs with different recipe IDs or changed requirements can give different results. Requires `world-displays` and `brewing-stands`.

**Compare fuel before loading a furnace.** Hold a clock and put fuel in your offhand. Aim at a furnace, smoker or blast furnace within six blocks and press sneak without clicking. The private reading shows burn time for the whole stack and how many standard recipes it could finish, plus any spare ticks. Two coal give 16 standard cooks in either a furnace (160 seconds) or a smoker (80 seconds). One bamboo gives 50 of the 200 ticks needed in a regular furnace. This uses vanilla speeds and visible, unmodified fuel components. Custom recipes, plugins and data packs can change the outcome.

If a recipe is already progressing, **Batch** shows how many pieces of your sample fuel the remaining inputs need **after the current burn**. It uses the actual recipe time and subtracts progress so far. For ten raw iron just started with one coal, try two bamboo in your offhand. You need eight bamboo to finish, so you're six short. Fuel waiting in the slot is excluded.

**Sneak-right-click with a clock in your main hand** to check a burning furnace, smoker or blast furnace. The private reading shows the time left on the current recipe and how long the current fuel will burn. After cooking finishes, you can still check the remaining burn time. An active brewing stand shows time left on the batch and remaining fuel charges.

**Check a mixed batch.** Keep a clock in your main hand and paper in your offhand. Sneak-right-click an unlocked stand with a brewing ingredient in the top slot. The timer adds the standard result for each visible bottle in menu order. Try redstone over Swiftness, an empty slot and Healing. Look for a longer effect in slot 1 and **No standard mix** in slot 3. You can check before adding fuel. Empty and hidden bottles keep their place but have no line.

**Put paper in your offhand** and sneak-right-click with the clock while a furnace, smoker or blast furnace is cooking. **Batch** estimates how long all remaining inputs would take at the current recipe speed, including progress on the first one. **This burn** shows how many inputs the fuel already burning can finish. For a fresh load of ten raw iron and one coal in a regular furnace, expect **8/10** before the first ingot finishes.

The batch estimate assumes continued cooking with room for the output. It excludes queued fuel, ignores future hopper changes and skips hidden inputs. The longer reading lasts five seconds. Ordinary timers last two seconds. Check again for a fresh estimate. This requires `world-displays` and the corresponding `furnaces` or `brewing-stands` setting. Locked blocks stay private.

## Campfire cooking

With `world-displays` enabled, lit campfires and soul campfires show how many items are cooking and the time until the next one finishes. The countdown uses each slot’s recipe time at 20 ticks per second. It ignores empty and disabled slots and disappears when the fire goes out.

**Sneak-right-click a lit campfire with a clock in your main hand** to see each dish and its remaining cooking time for two seconds. Only you see this list. Items with hidden tooltips are omitted.

## Behavior and limits

- Beacons show the pyramid tier and effect range in blocks, including custom ranges reported by Paper. The second line distinguishes a stronger power such as **Speed II** from two separate powers such as **Speed + Regeneration**. This requires `world-displays`.
- An idle furnace, blast furnace or smoker with input shows **No fuel** when the fuel slot is empty and the last fuel has burned out. **Full →** points to an output stack at its limit. The progress bar takes priority during cooking.
- Shelf preview stacks are sent only to clients. They are never inserted into the shelf inventory, so breaking a shelf, hoppers, and redstone cannot extract preview items.
- A shelf has three display slots. A pair in front of a double chest shares six. Extra unique items appear only when rotation is enabled. Separate shelves on other containers show the same three items per page.
- Locked containers and containers with pending loot tables do not show previews or open through shelves. Open a loot container normally first. Both halves of a double chest are checked. Workstation previews, inventory animations, hopper transfers and dispenser effects also hide items from locked containers and containers with pending loot.
- Blocked chests cannot be opened through shelves. Shulker boxes require an unobstructed block in their opening direction, a conservative check that can reject partial obstructions too.
- A full beehive or bee nest shows **Smoke detected** or **No smoke** beneath its honey level. This follows the hive’s current campfire smoke state and clears after harvest. It requires `world-displays`.
- With `world-displays` enabled, the last layer of a composter changes from **Compost 7/8** to **Compost Ready ✓** when the bone meal is ready to collect.
- Opening a shelf dispatches a linked-container interaction and the standard inventory-open event. Placed items use virtual block-place and block-break events in the occupied air space alongside normal interaction events. Check compatibility with protection plugins that require an actual block at that position.
- With `workstations` enabled, opening a crafter shows how many of its nine slots are enabled and whether it’s powered. The status disappears when all slots are enabled and power is off.
- Preview visibility is shared with anyone who can see the shelf, like a public storage label. Region permissions are checked when opening, not when viewing the preview.
- LumiView removes book pages, packed inventories, lodestone targets, map decorations, custom plugin data and tooltip-hidden names and lore from outgoing shelf and item models. The server keeps the original for matching, permitted reading and pickup. Models also omit swallowed blocks in sulfur cube buckets and nested items left after use. Visible crossbow loads use one plain arrow or rocket to show the loaded state. Models that depend on a filled bundle or a compass target can look different. Visible names, lore and normal hover tooltips can still reveal information about the item. Keep private items out of public previews.
- With `world-displays` enabled, filling, draining or washing items in a cauldron briefly shows nearby players the remaining water or powder snow level, a full lava cauldron, or **Empty**. Rain and dripstone filling do not trigger labels.
- Designed for ordinary Paper servers, not Folia. Shelves placed by external world editors require a chunk reload or plugin restart to be discovered.

## Plan irrigation

**Plan a whole field with string and a water bucket in your offhand.** Press sneak at opposite corners of a level rectangle. Aqua dots mark where to dig water holes. The reading counts the water tiles and the remaining planting spaces. On an **18 × 18** field, dig four holes for up to **320 crops**. Count from the west and north edges starting at 1. Use rows 5 and 14 in both directions.

Spacing is nine blocks, with up to four blocks of farmland on each side. Fields with more than 64 water tiles show up to eight nearby rows and columns at a time. Walk across the field and click **Refresh** on `/lv measure` to see more. The layout uses `block-measurements`, assumes ordinary soil and water rules and reads no blocks inside the rectangle.

**Hold a water bucket, aim at dirt, grass, a dirt path or farmland within six blocks and press sneak.** A private outline marks a 9 × 9 field. Dig out the center block and put water in its place to irrigate up to 80 other tiles on level ground. Farmland can also draw from water one block above it.

**Switch to an empty bucket, aim at existing water and press sneak** to check its reach without scooping it up. This works on flowing water and waterlogged blocks too. The outline covers only the tile you aimed at. Each other water tile has its own reach.

Neither outline scans neighboring blocks or changes terrain. Planning a new water tile skips the Nether. Both gestures require `world-displays` and `farm-inspection`. Use `/lumiview hide activity` to hide them.

## Checking crops and eggs

With `world-displays` enabled, **sneak-right-click with both hands empty** to privately check wheat, carrots, potatoes, beetroot, melon or pumpkin stems, nether wart, cocoa, pitcher crops and torchflowers. The label shows the current growth stage or **Fully grown**, plus soil moisture if farmland is underneath. You can also inspect farmland directly. Each reading lasts two seconds.

To check without clicking, **hold bone meal in your main hand, aim within six blocks and press sneak**. This also works on sweet berry bushes and individual cave vine segments. Sweet berries are ready to pick at stages 2/3 and 3/3. Glow berries show as ready only on a segment that has fruit. No bone meal is used. Set `farm-inspection: false` to disable both gestures.

Check either half of a tall pitcher crop for the same soil reading. A torchflower shows **Growth 1/2** just before it blooms. An attached melon or pumpkin stem tells you which direction to look for the fruit.

Use either gesture on turtle or sniffer eggs to see their hatch stage. Turtle nests also show the number of eggs. Stage 3/3 means the egg has reached its last crack stage and still needs to hatch.

**Check the ground with bone meal.** Turtle eggs need sand to hatch. A sniffer egg can hatch elsewhere, but a boost block such as moss speeds things up. The extra line checks the block currently underneath using the server’s tags. It can’t predict the next crack time.

**Check a composter with bone meal.** Aim at the composter and press sneak to see how many layers it still needs, whether it’s settling or whether bone meal is ready. Put a compostable sample in your offhand to estimate the chance of adding the next layer and the chance of filling the composter with that stack. For example, with one layer left, two wheat seeds have a 51% chance together. An empty composter always accepts the first piece under vanilla rules.

The estimate uses the material’s normal chance. Custom data packs and server plugins can change the result. Concealed samples and items with custom composting rules show only progress. This gesture uses `farm-inspection` and consumes nothing.

## Checking a hive

**Hold shears or a glass bottle, aim at a beehive or bee nest and press sneak.** Your action bar shows the honey level and whether campfire smoke reaches the hive, even before it fills. A small arrow above the hive points to the exit. Lime means clear and orange means blocked. Try placing a slab in front of the opening. Even a partial block with a collision shape blocks a normal departure.

Bees may still stay inside because of time, weather or their own timers. The exit check skips space in unloaded or unsent chunks. Only you see the check, which collects nothing and uses the `farm-inspection` setting.

**Follow a bee’s route.** Aim at a bee within six blocks and tap sneak without clicking. Hold a beehive or bee nest to see whether it has nectar, any remaining hive entry delay and the direction to its saved hive. Switch to a flower pot to check its remembered flower. Directions start at your position and only appear for locations in chunks you’ve received. A bee can remember a site after the block has changed. This uses `animal-inspection` and never opens the hive.

## Checking villagers and wandering traders

With an **emerald in your main hand**, aim at a villager within six blocks and press sneak without clicking. Only you see their profession, level, progress toward the next level and restocks used today. Babies show growth time. Unemployed villagers and nitwits have no trade progress. The emerald check never opens a trade menu or requests offers.

Aim at a visible wandering trader the same way to check its departure timer. The timer pauses while the trader is trading. Set `trader-inspection: false` to turn off these readings independently of `animal-inspection`. Both use `world-displays` and respect `/lumiview hide activity`.

**Check a cure.** Hold a regular golden apple, aim at a zombie villager within six blocks and press sneak without clicking. The message above your hotbar tells you whether Weakness is missing or how long you have to use the apple. Once the cure starts, repeat with an emerald to estimate the time left, even if you used your last apple. Curing can speed up. The check uses `trader-inspection` and never consumes an apple.

**Take price notes.** Keep a book and quill in your offhand. Open a villager or wandering trader’s trading window, select some rows in the sidebar and close the window yourself. Only you see the last five distinct selections in chat. Select the same row again to refresh it. You can check prices without buying anything.

Each quote gives the row number, the price you saw including discounts, any second ingredient, the result and the trades left **when you selected it**. Prices and stock can change afterward. An enchanted result shows up to two visible enchantments with their levels and a count of any others. Visible curses come first in red. Try comparing two librarians’ books.

**Click Copy list** in the private message to copy the materials for one purchase of each available trade in your notes. Two trades costing 9 and 5 emeralds give you `?14x =emerald`. A second ingredient gets its own line. Sold-out rows are skipped. Paste the list onto page one of a book and quill, then use the [shopping list controls](#search-with-a-shopping-list) to check your supplies. The list uses material IDs, so check any special item requirements yourself.

**Price a larger order.** Write `?17x =bread` on page one of your offhand book and quill. Select a bread trade, then close the window. If the trader offers four bread for one emerald, **Order 17 · 3 spare** copies a list for five emeralds. If only three purchases remain, **Order 12/17** copies the three emeralds needed for the available twelve bread.

Each matching row has its own order using the price, second ingredient and stock at selection. Compare offers separately. The goal matches the full result material ID, so check any enchantments in the quote before buying.

Quotes skip hidden items and leave the book untouched. Forced closes and custom shop windows give no notes. The same trader and activity settings apply.

## Check a piglin before bartering

Hold a **gold ingot** in your main hand, aim at a visible piglin within six blocks and press sneak without clicking. Your action bar shows whether the adult can barter, is already admiring an item or has bartering paused. Babies and brutes never barter. If the piglin's AI is inactive, keep your gold.

**Test an item first.** Hold a gold nugget in your main hand and a sample in your offhand, then aim at an adult piglin and press sneak. Try a clock, a gold ingot and a stone block. With default rules only the ingot pays for a barter. A clock earns **Valued · No barter**. The sample check includes server-defined items for that piglin and skips hidden tooltips.

This checks the piglin at that moment. It can still attack, move away or be interrupted. The check spends nothing and uses the `trader-inspection` setting.

## Checking animals

**Check a golem frame before placing the head.** Hold a carved pumpkin or jack o'lantern. Aim at the block directly below the future head within six blocks and press sneak without clicking. Aqua dots show where to add blocks, red dots mark obstructions and orange shows the head position. Place the head last.

- For an iron golem, aim at the center of the horizontal bar of the T. The guide chooses the direction that needs fewer changes. Keep all four corners of the 3 × 3 frame air, including the two spaces beside the feet.
- For a snow golem, aim at the upper of two stacked snow blocks.
- For a copper golem, aim at one full copper block. The server's copper tag determines which blocks count.

The check covers upright frames. It leaves the structure untouched and does not test build permissions or mob spawning rules.

**Check before shearing.** Hold shears and press sneak while aiming at a mob within six blocks. Sheep show the wool color when ready. Snow golems, bogged, copper golems and sulfur cubes show whether you can shear their pumpkin, mushrooms, antenna item or swallowed block. On a mooshroom, look for a warning that shearing turns it into a cow. If a suspicious stew is ready, collect it with a bowl first.

The preview uses no durability and leaves the mob alone. Young sulfur cubes and those with a lit fuse cannot be sheared. When both inspections are enabled, a shearable mob in front of a hive gets the reading. Use a glass bottle to check the hive behind it.

**Preview an iron golem repair.** Hold iron ingots, aim at an iron golem within six blocks and tap sneak without clicking. See how many hearts one ingot would restore and the total ingots needed. A golem with 20 of 50 hearts would reach 32.5 hearts and need three ingots in all. Yellow means the held stack is short. The estimate uses the golem’s maximum health and the normal 12.5 hearts per repair. It spends nothing and uses `animal-inspection`.

**Sneak-right-click an animal with a clock in your main hand** to check growth, breeding cooldown or time in love mode. The private reading follows the animal for two seconds. This requires `world-displays` and `animal-inspection` (both enabled by default).

For a hands-off check, **hold the clock, aim at a nearby animal and press sneak**. This works up to six blocks away and leaves tamed mounts’ inventories closed. Walls block the reading.

**Plan a boat trip.** Hold a boat or bamboo raft, aim within six blocks and press sneak without placing it. Try a version with a chest and one without.

- Aim at a friend to see whether you can travel together. A chest takes the second seat.
- Aim at a mob to check its current width and the server’s automatic boarding exclusions. Try a calf, an adult horse and a fish. Load the mob before you start rowing.
- Aim at a boat on the water to count visible riders and compare its capacity with the one in your hand. Hidden passengers stay private. This never checks chest contents.

A width match does not guarantee boarding. Collisions, passengers and server rules still apply. The reading is private and uses `animal-inspection`.

**Plan a camel ride.** Aim a saddle at a camel or camel husk within six blocks and press sneak. Look for **Saddle to steer** on an adult without one, or **Saddle unavailable here** if the server excludes this mount. The check shows sitting or dashing and counts visible riders out of two. A hidden passenger can still take a seat. This leaves the saddle and inventory alone.

**Compare mount armor.** Hold a clock and put horse or nautilus armor in your offhand. Aim at your own adult mount within six blocks and press sneak. Zombie horses and zombie nautiluses work too. Read the current piece on the left and your sample on the right. Green means an increase, red a decrease and gray a tie.

Try diamond horse armor on a horse wearing iron. Expect **Armor 5 → 11** and **Toughness 0 → 2**. A netherite piece also shows knockback resistance. These numbers describe the two items. They exclude the mount's base stats and status effects. No equipment changes. Concealed or customized equipment rules and attributes skip the comparison.

**Check an underwater mount.** Aim a saddle at a nautilus or zombie nautilus within six blocks and tap sneak. Young mounts need time to grow. A wild adult suggests pufferfish if the server accepts them for taming. On your own adult, check the saddle and the single seat. Another player's tamed mount gives no reading.

**Check a pig or strider before riding.** While on foot, hold a **carrot on a stick** for a pig or **warped fungus on a stick** for a strider. Aim at the mount within six blocks and press sneak. Check for a saddle, shivering or a boost already in progress. Try the other rod to see which one you need.

A fresh carrot on a stick gives four boosts at the base cost of seven durability each. A strider boost costs one. The last boost can leave you with a fishing rod. Unbreaking can extend the estimate. The reading uses no durability and leaves the mount alone.

**Watch a lead while walking.** Hold a spare lead, aim at a mob or boat leashed directly to you within 16 blocks and press sneak without clicking. Keep the lead in your main hand. For ten seconds the action bar updates twice a second, even after you turn to walk away. It measures between hitbox centers, including height. Yellow means within three blocks of the standard breaking distance and red means within one block or closer. The default limit is 12 blocks, or 16 for ghasts including Happy Ghasts. Server settings can change it. Switch items or press sneak while aiming away to stop.

**Check a stranded fish.** Hold a nautilus shell with a water bucket in your offhand, aim at a fish, tadpole or axolotl within six blocks and tap sneak. See whether it's in water or how long until the next expected drying damage. Rain also protects axolotls. The reading includes the server's bucket flag except on tadpoles, which always have it. This overrides the school check and never catches the animal.

**Find the school leader.** Aim a nautilus shell at a cod, salmon or tropical fish within six blocks and tap sneak. See whether it swims alone, leads or follows, plus the school's reported size and capacity, including the leader. On a follower, an aqua dot marks the leader for you. If the leader is hidden, obstructed or more than eight blocks away, you only see that the fish is following. This uses `animal-inspection` and leaves the school intact.

**Identify an aquarium animal.** Hold a name tag in your main hand, aim at a tropical fish, axolotl or salmon within six blocks and press sneak without clicking. Tropical fish show the localized name or pattern you’d see on a bucket, followed by separate swatches for the body and markings. Axolotls show their variant and salmon show their size. The tag can be blank. The check leaves names and animals untouched.

**Compare a catch with your tank.** Hold a bucket of tropical fish, aim at another tropical fish and press sneak. Green means the pattern and both colors match. Yellow lists the differences. Try the same gesture with a bucket of salmon to compare sizes or a bucket of axolotl to compare variants. The animal stays in the bucket. Missing or concealed variant details give no comparison.

**Check a brush before collecting scutes.** Hold a brush, aim at an armadillo within six blocks and tap sneak without clicking. A baby shows its growth. An adult can be brushed even while rolled up. Each brushing costs 16 durability before Unbreaking. **Brush may break** means you can make one more attempt at that cost. Creative mode, unbreakable brushes and hidden durability skip the estimate. The preview never rolls loot.

**Follow a nesting turtle.** Aim at a turtle within six blocks, hold seagrass and press sneak without clicking. If it carries eggs, the direction and distance point from you to its home beach. **Near home** means the turtle is within nine blocks of its home block’s center. It still needs reachable sand with air above it. Check again for **Laying eggs**. The reading never loads the destination or feeds the turtle.

**Check a mooshroom with a bowl.** Hold a bowl, aim at a mooshroom from within six blocks and press sneak without clicking. A red adult normally gives mushroom stew. For suspicious stew, feed a brown adult a small flower first. Check again before using another flower. The reading tells you when to use the bowl and leaves the effect a surprise. Calves show their growth or age lock.

**Compare a goat horn.** Hold a horn, aim at a goat from within six blocks and press sneak without clicking. Check for a regular or screaming goat and the number of horns left. Young goats show **Growing**. **Same group** means the server lists your horn among that type of goat’s possible drops. The individual goat could drop a different horn.

**Test a ram wall.** Aim the horn at a block within six blocks and press sneak. Green means the block can break a goat’s horn when rammed. Try stone and cobblestone. Check the lower and upper blocks separately since either can count. The test uses the server’s `snaps_goat_horn` block tag and leaves your horn silent.

**Plan a sniffer pen.** Hold a pitcher pod, point at a block within six blocks and press sneak to check the material against the server’s diggable block tag. Try grass, moss and stone. A sniffer still needs a path to the spot and may remember digging there.

**Follow a sniffer’s dig sites.** Hold a pitcher pod, aim at the sniffer from within six blocks and press sneak. The action bar shows its current activity. Orange dots mark remembered sites you can see within 12 blocks, including across a chunk border. Walk around a wall and check again. These are past digs. The sniffer still picks its own next spot.

**Check a tadpole before feeding it.** Hold slimeballs in your main hand, aim at a tadpole within six blocks and press sneak without clicking. Read the time until it becomes a frog, followed by estimates for one slimeball and the useful portion of your stack. A newly hatched tadpole starts at 20 minutes. One feed cuts that to 18 minutes. Eight would bring it to 8 minutes 39 seconds.

Each feed saves 10% of the remaining time, rounded down to whole seconds. **Save your slime** means another feeding would save no time. Age-locked tadpoles show **Age locked**. These estimates assume normal ticking and immediate feeding. The preview spends nothing.

**Check a sulfur cube with the same slimeballs.** A young cube shows the time to adulthood and the effect of one feed or several. An adult needs an **empty bucket** for pickup. The block it swallowed goes with it. A lit fuse takes priority over the pickup hint.

**Test a block before a sulfur cube swallows it.** Hold sulfur in your main hand with your offhand empty. Aim at an adult cube within six blocks and press sneak to see the material inside. Put a sample in your offhand and repeat. Look for **Can swallow**, **Already inside**, **Would swap for** or **Cannot swallow sample**. The preview leaves both items alone.

Try oak planks for **Bouncy**, a honeycomb block for **Sticky** or wool for **Light**. These labels follow the server’s standard sulfur cube item tags. Custom packs can combine traits or define different behavior. A renamed sample of the same material still counts as the same block.

**Sort captured cubes.** Hold a bucket of sulfur cube and press sneak to identify its block and trait. Put a second bucket of sulfur cube in your offhand to compare them. Try oak and spruce planks for different blocks with the same trait, then swap one for wool. Hidden names or contents suppress the comparison. Both cubes stay in their buckets.

**Raise a happy ghast.** Hold snowballs, aim at a dried ghast within six blocks and press sneak. **Add water** means the block is dry. Once waterlogged it needs three hydration steps and a final step to spawn a ghastling. At **3/3**, leave it submerged. Random ticks affect the wait. Repeat the gesture on the ghastling for a growth preview with your snowballs. No snowballs are thrown or fed.

**Check a group flight.** Aim a harness at an adult happy ghast within six blocks and press sneak. Check whether it has a harness and compare its color with yours. **Visible riders 2/4** counts only passengers you can see. Hidden riders may still occupy a seat. The check leaves everyone aboard and both harnesses in place.

**Check before using a golden dandelion.** Aim at a baby animal or tadpole within six blocks and press sneak with the flower. Read the remaining growth time or the current age lock. Using the flower resets progress on both locking and unlocking. A baby villager or undead horse is normally excluded by the server’s age lock tag. The preview consumes nothing. After using the flower, allow two seconds before using another one.

**Match a frog to a froglight.** Hold magma cream and press sneak while aiming at a frog within six blocks. A temperate frog produces ochre, a cold frog produces verdant and a warm frog produces pearlescent. Hold a froglight instead to compare your sample. Aim at a magma cube with either item to see if it is small enough for a frog to eat (size 1). The check respects the server’s frog food tag. Colors assume standard loot tables.

**Check an allay before spending an amethyst shard.** Hold the shard in your main hand, aim at an allay within six blocks and press sneak without clicking. Play a disc in a nearby jukebox and check again. The action bar turns green when the allay is dancing and ready to duplicate. After a duplication, check either allay for its remaining cooldown. This uses the same animal settings and leaves your stack untouched.

**Test an allay’s item filter.** Hold a note block with a sample in your offhand, aim at the allay and press sneak. Try a renamed version of the item it holds, then two tipped arrows with different effects. Names and durability don’t affect a match. Potion contents do. Hidden samples give no comparison. A green result means the filter matches. Pickup still depends on space, game rules and the allay reaching the drop.

**Put a bowl in your offhand while holding the clock** to check what you can feed the animal. Try carrying wheat, carrots and seeds, then inspect a cow, a pig and a chicken. Your private list shows up to three food types and counts from your hotbar and inventory. It skips hidden items and packed supplies. Check again after restocking. The list follows what the animal recognizes as food. Age, taming and cooldowns can still affect feeding or breeding.

**Plan a feeding for a young farm animal.** Keep the clock and bowl in hand and check a calf, baby mooshroom, piglet, lamb, chick, kid, rabbit or ghastling. When you carry suitable food, the action bar estimates time to adulthood after one feed and after as many useful portions as you have. The second estimate includes food types beyond the three shown in the list.

For a newborn calf and eight wheat, expect **Adult in 20m 0s · 1 → 18m 0s · 8 → 8m 39s**. Actual times change as the animal grows. **Save your food** means a feed would no longer shorten the wait. No food is consumed.

Check your own **wolf, cat or parrot** the same way to see current and maximum hearts and whether it is sitting. Hearts turn red at a quarter health or below. Only the owner sees these details. Pressing sneak leaves the pet's pose unchanged.

**Check your chances of taming a wild animal.** Hold a clock with treats in your offhand. Aim within six blocks and press sneak. Try bones for a calm wolf, raw cod or salmon for a cat, seeds for a parrot or pufferfish for an adult nautilus or zombie nautilus. A pufferfish bucket works too. The server's food tags determine which fish and seeds qualify.

The estimate covers at least one success if you can use every item in the stack. Three bones give about a **70%** chance. Ten seeds give about **65%** for a parrot. Each try is independent. These are standard game odds, and server plugins can change the outcome. The preview uses nothing.

**Check a parrot treat first.** Hold a clock, put a cookie in your offhand and press sneak while looking at a wild or tame parrot. A red warning appears for items in the server's `parrot_poisonous_food` tag. The preview does not prevent feeding. Keep the cookie away from the bird.

**Plan a feeding.** Hold a clock with food in your offhand, aim at your injured wolf or cat and press sneak without clicking. Try steak for your wolf or raw cod for your cat. The action bar previews hearts after one portion and the total portions needed for full health. Green means the offhand stack is enough. Yellow means you need more.

For example, a wolf at 6 of 20 hearts would reach 14 hearts after one steak and need two steaks in total. The preview uses the server’s food rules and your pet’s current maximum health. It spends nothing. Other plugins can change the actual healing.

**Feed an underwater mount.** Hold a clock and put a fish or fish bucket in your offhand. Aim at your own injured adult nautilus or zombie nautilus and press sneak without clicking. Raw cod and a bucket of cod each restore up to two hearts. Try cooked salmon for up to six. The preview checks the server’s food rules, spends nothing and leaves the fish in the bucket.

**Try a collar color.** Keep the clock in your main hand and put dye in your offhand. Aim at your wolf or cat and press sneak. The action bar shows swatches for the current and proposed colors, or **Already wearing** if they match. You can compare different dyes without changing the collar or spending a dye.

**Aim at your wolf with armadillo scutes in your main hand and press sneak** to estimate repairs on damaged wolf armor. You see how far the held scutes would get you and how many you need in total. Each scute restores one eighth of the armor's maximum durability, rounded down. The wolf must sit for the actual repair. The preview spends nothing and uses the `animal-inspection` setting.

Adult chickens show the time until their next egg, except for chicken jockeys. Sheep show shearing readiness and goats show remaining horns. Bees carrying nectar, turtles carrying or laying eggs, and mooshrooms ready to give suspicious stew also show that status. The reading leaves the animal and any resources untouched.

**Compare two adult sheep.** Hold wheat in your main hand and a clock in your offhand. Aim at the first sheep and press sneak to mark its current wool color. Swap hands, point at a different adult sheep and press sneak again to see the possible lamb colors. Press sneak without clicking to keep your wheat.

You can try several partners in 30 seconds. Mark again after dyeing the first sheep. The color is saved separately from your horse comparison. Hiding activity, dying, changing worlds or leaving the server clears both marks.

**Try a wool color before breeding sheep.** Hold a clock with wool in your offhand, aim at an adult sheep and press sneak. The wool stands in for the second parent's color. Try blue wool with a white sheep for light blue. If no two-dye recipe matches, the lamb inherits either parent's color with equal odds.

The private action bar checks the server's current recipes without crafting, dyeing or feeding. Hidden results, unsupported recipes or conflicting results for the two parent orders show an unknown color. Plugins that change the offspring can still affect the outcome.

**Compare two adult horses.** Hold a saddle with a clock in your offhand, aim at the first horse and press sneak. Swap hands and press sneak at other horses for 30 seconds. Your action bar shows how much each gains or loses in maximum hearts, speed and jump strength compared with the first horse. An equals sign means the displayed values match. These are base attributes, so gear and temporary effects don't affect the comparison. Jump strength is the underlying attribute value.

**See how high a horse can jump.** With a clock and an offhand feather, aim at an adult horse and press sneak. A private line beside it extends from hoof level to an orange dot at the estimated peak. The action bar gives the rise in blocks and the time to reach it in ticks. This assumes a fully charged jump from ordinary ground, base jump strength, standard gravity and no obstacles. Actual clearance depends on your approach and timing.

**Preview possible foal traits.** After marking the first horse, hold the clock in your main hand and put a golden carrot in your offhand. Aim at a different adult horse and press sneak. Your action bar shows the possible ranges for maximum hearts, speed and jump under standard breeding rules. Each foal gets a random roll for each trait. This preview spends nothing and works even before taming or while a horse is on cooldown.

Mark another horse to replace the reference. Hiding activity, dying, changing worlds or leaving the server clears it. Untamed horses, donkeys, mules and llamas show their temper. Pack animals show their chest capacity even before you attach a chest. The reading never opens or counts the contents of a pack.

## Harvest totals

Pick sweet or glow berries, shear a sheep or hive, or carve a pumpkin with shears. Only you see the harvest total above the last target. Harvest the same item again within two seconds to add to that total. A different item starts a new count, and mixed drops show a single item total. Items with hidden tooltips are excluded.

This counts the drops Paper reports during harvesting. Picking the items up is separate. Use `/lumiview hide activity` to hide these hints or set `harvest-hints: false` to disable them server-wide. This requires `world-displays`.

## Verification

### Automated checks

With Java 25, run the following from the project root. On Windows, use `gradlew.bat`.

```sh
./gradlew clean compileJava compileTestJava lint test check build
```

The wrapper downloads Gradle. Both compile tasks typecheck Java. The `lint` task recompiles production and test sources with compiler warnings treated as errors, excluding dependency class files and annotation processing. The test report is in `build/reports/tests/test/index.html` and the server plugin is in `build/libs/`.

The tests cover storage links, locks and pending loot, preview selection, hover geometry, model bounds, item metadata, placement and pickup, protection callbacks, save failures, timers, personal visibility and cleanup.

### In-game checks

Use a Paper 26.3 test server with PacketEvents installed. Back up the world and `plugins/LumiView/potions.yml` before testing restarts. Start with [the four examples](#first-things-to-try), then check the areas affected by your changes.

| Area | What to try | Expected result |
| --- | --- | --- |
| Shelves | Try all four facings, single, double and trapped chests, and other [supported containers](#shelves). Change items by hand and hopper. Use both hands, sneak, power a shelf, then break either block. | Previews follow the linked contents. Furnace, brewing and crafter menus work normally. Preview copies never enter player inventories. |
| Hover and protection | Aim at occupied and empty slots, both sides of a double chest, real shelf items, named and enchanted items and potions. Test locked and blocked containers, walls, range and protected areas. | The target follows the correct slot. Hidden tooltips stay hidden. Opening or editing in a protected area respects the server’s rules. |
| Bottles | Mix drinkable, splash and lingering potions, custom potions, dragon’s breath, honey, experience, ominous and empty bottles. Try both hands, including an empty bottle at a hive. | A group holds up to four. A placement gesture prevents ordinary bottle use. Click or punch a specific bottle to get it back with its metadata. |
| Books | Mix all book types, including signed and differently enchanted books. Add with either hand, try a fifth book and a bottle, then take the books from the top. | The count stops at four. A bottle cannot join a pile. Each book keeps its own pages, enchantments and place in the stack. |
| Edits and persistence | Try Survival, Creative and Adventure, duplicate clicks, full inventories, denied placement and retrieval, and occupied spaces. Remove supports using pistons or explosions. Reload chunks and worlds and restart the server. | The display and inventory agree. No duplicated items or leftover models. Saved groups retain order, metadata and rotation. Check that all items return after losing support. |
| Two viewers | Watch a partner double-click a stack in public storage, then collect items entirely within their own inventory. Try [supply requests](#show-an-item-to-another-player). | A collection involving public storage animates once. Inventory-only activity stays private. Each viewer sees only their own supply count. |
| Drops and cleanup | Drop ordinary and named stacks, merge, move with water and partly collect via players and hoppers. Try hidden items, two viewers and the 16-block range. | Labels track the stack and disappear on pickup, despawn, disconnect, chunk unload and plugin disable. |
| Instruments | With world displays on, tune through positions 0 to 24. Test copper trumpets and mob heads. | The three F♯ positions and trumpet variants are distinct. Mob heads have no tuning number. |
| Animals | Inspect a chick, an adult chicken and a sheep before and after shearing with a second player watching. Try locked ages. | Only the adult chicken has an egg timer. Locked ages have no growth countdown. Only the inspecting player sees the reading. |

See [Paper project setup](https://docs.papermc.io/paper/dev/project-setup/), [Shelf inventory](https://jd.papermc.io/paper/26.3/org/bukkit/inventory/ShelfInventory.html) and [Containers](https://jd.papermc.io/paper/26.3/org/bukkit/block/Container.html).
