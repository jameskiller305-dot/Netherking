# NetherKing (Paper 1.21.11, Java 21)

Paper plugin: Nether King kingdom, circular vault with mechanical door, Nether-entry cinematic,
and the Shard of the Fallen Nether God with its Wrath of the Fallen God ability.

## Status
The source has been syntax-checked with javac. It has NOT been compiled against the Paper API
and has NOT been run on a server. Treat the first build as untested; see TESTING.md.

## Build
Requires JDK 21 and Gradle 8.10+ with access to https://repo.papermc.io.

    gradle build

The jar is written to `build/libs/NetherKing-1.0.0.jar`. Drop it into `plugins/`.

## Resource pack
`dist/NetherKing-ResourcePack.zip` supplies the animated crimson shard texture and item model.
Set it as the server resource pack (`server.properties`, `resource-pack=`). The pack uses
pack_format 75; verify this against the 1.21.11 client if the pack shows as incompatible.

Not included: a recorded voice line. Set `cinematic.voice-sound` to a sound event from your
own pack to play it. With it empty the plugin plays a warden roar and shows the line as a title.

## Commands (all permission controlled)
| Command | Permission |
|---|---|
| `/build netherkingcastle` | netherking.build |
| `/build netherkingvault` | netherking.build |
| `/build confirm` / `cancel` / `status` | netherking.build |
| `/netherking give [player]` | netherking.admin |
| `/netherking cooldown <reset\|check> <player>` | netherking.admin |
| `/netherking door <list\|open\|close\|repair> [id]` | netherking.admin |
| `/netherking reload` | netherking.admin |

`netherking.shard.use` (default true) allows using the shard. `netherking.door.use` is checked
by vault buttons only if you deny it explicitly.

## Behaviour notes
* Castle: stand on the ground at the centre. Needs 135 blocks of headroom, so it does not fit in
  the Nether. It builds the 500x500 footprint, flattening terrain, and places a functional portal
  frame at the south end of the south avenue. The castle is modelled on the reference screenshot:
  grey stone-brick gothic castle facing south, great pointed gateway with rose window, twin gate
  turrets, tall central tower, slim needle spires and big round towers, all with crimson spires;
  skeleton-skull and red-banner facade decoration; lava forecourt ponds either side of the
  approach road; lava moat and canal with stone bridges; striped red/white market tents with
  crimson fence lines and lanterns across the south half; crimson and turquoise (warped) giant
  trees; basalt/magma rock outcrops; orange beacon beams (iron-base beacons with orange glass).
  The old inner curtain wall and keep were replaced by this castle. Beacons use real beacon blocks,
  so players can open them; they are in the corruption protected list.
* Vault: run it where there is at least 40 blocks of rock beneath the surface. The entrance
  stairs rise south of the build point. Chest contents are filled as each chunk is placed.
* Vault door: a 15-block disc that rises into the wall. Moving blocks are barrier blocks with
  block-display visuals; entities in the path are moved to the nearer side. State is saved in
  `doors.yml`; `/netherking door repair <id>` rebuilds it.
* Builds are chunked on a per-tick time budget (`build.budget-ms-per-tick`). The plan is generated
  on the main thread first, so expect a pause of several seconds for the castle. If the server
  stops mid-build the structure is partial; rerun the command to rebuild.
* Cooldown is stored per player UUID with a wall-clock expiry in `cooldowns.yml`.
* Wrath player effects (damage, wither, blindness, slowness, weakness, burning, armor wear) are
  configurable; the original prompt was cut off at that list so these are chosen defaults.
* Protection: damage goes through `Player#damage(amount, caster)`, so PvP-denying regions block it,
  and the effects are skipped for that player. Corruption passes candidate blocks through an
  `EntityExplodeEvent` so region plugins can veto them.
* Screen shake uses the hurt-camera animation. The red vignette uses a per-player world border.

## v2: Java + Bedrock visuals

**Why Bedrock players saw nothing.** The old Nether God, beam and vault door were made of Java display
entities (`BlockDisplay`). Geyser does not translate those, so Bedrock clients never received them.

**The fix.** Every major visual is now made of things both editions render identically:

| Feature | Now built from |
| --- | --- |
| Nether God (skeleton, both raised hands, emergence) | client-side "fake blocks" (`fx/FakeBlocks`, `fx/GodModel`) + particles |
| Energy orb, crimson beam, impact bubble | fake blocks + particles |
| Vault door spin | the door is a disc of REAL blocks; its face pattern is re-placed every 2 ticks while it rises |
| Portal cinematic | potion effects (darkness/blindness/nausea) + fake-block vortex and eyes + particles + titles + sound |
| Shard | resource-pack item (Java) / Geyser custom item + Bedrock pack (Bedrock) + particle aura (both) |

Fake blocks are sent with `Player#sendBlockChange`; the server world is never modified for them, they are
restored for every viewer when the effect ends, and they are re-sent periodically so a client that reloads
a chunk does not lose them. Players within `wrath.view-radius` see them, all synchronised.

### Resource packs (build with `python3 tools/build_packs.py`, output in `packs/`)

* `NetherKing-ResourcePack.zip` - Java pack: animated crimson-crystal shard + the King's voice sound event.
  Set it as the server resource pack as before.
* `NetherKing-Bedrock.mcpack` - Bedrock pack: shard icon + voice. Put it in Geyser's `packs/` folder.
* `geyser/netherking_mappings.json` - put in Geyser's `custom_mappings/` folder (Geyser 2.6+): maps the
  shard's `netherking:fallen_shard` item model to the Bedrock icon. Without it Bedrock players still get
  the full particle aura but see a plain Echo Shard icon.
* **Voice:** the clip shipped is a synthesized placeholder growl (this build environment has no speech
  engine). The words "You do not belong. Return now... or seek death." are shown as timed titles. To get real
  speech, put any recorded or TTS clip at `tools/king_voice_source.wav` and re-run `build_packs.py`; it is
  deepened, given reverb and written into both packs.

### New / changed commands and settings

* `/netherking cinematic [player]` replays the Nether entry cinematic anywhere (admin test).
* `cinematic.*` (no cooldown any more; plays on every Nether arrival, never twice at once),
  `wrath.king-scale`, `wrath.king-distance`, `wrath.view-radius` - see `config.yml`.

### Castle, vault

* Castle interior: decorated great hall (banquet tables, fireplaces, knight statues, floor medallion), open
  central nave with galleries, ladder and observatory, library / armory / barracks (west wing), kitchen /
  royal bedchamber / war room (east wing), gatehouse guard rooms. Some chests carry the normal loot pools.
* Vault: starburst floor inlay, ribbed ceiling with crimson oculus, 24 giant pillars, Nether statues (ghast,
  blaze, wither skeleton, piglin, guardians), treasure mounds and a central hoard, ornamented door frame,
  mezzanine gallery with two stairways, banners, skulls and chandeliers in every chamber.
