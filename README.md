# Waystones
Craft and place waystones that players can organically discover either in-game, or your server map, and travel between them.

[![Latest release](https://img.shields.io/github/v/release/storgephobia/waystones?include_prereleases)](https://github.com/storgephobia/waystones/releases)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.2%20%7C%2026.3-blue?logo=minecraft)](https://papermc.io)
[![Server](https://img.shields.io/badge/Server-Paper%20%7C%20Folia-informational)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)](https://adoptium.net)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

## ✨ Overview

Transform your travels with Waystones. Place waystones to set up teleportation points throughout your world, discover the ones other players have built as you explore, and jump between them. You can always get back home in a snap, or visit your friends in an instant.

This is a fork of the original plugin by Mizarc; see [Credits](#-credits).

### From the original plugin

- 🧱 **Physically grounded**: warps are bound to a real waystone structure in the world, which makes the experience far more immersive.
- 🖱️ **Intuitive menus**: manage a waystone entirely through click menus. No commands needed.
- 🔐 **Easy access control**: keep a waystone to yourself, open it to friends, or leave it out for the public to find.
- 💰 **Teleportation fees**: make players work for it with XP, items, or an economy plugin.

### Added by this fork

- 🆕 **Version updates**: updated for 26.2 – 26.4.
- 📱 **Bedrock support**: GeyserMC and Floodgate players use built-in Bedrock menus.
- 🗺️ **Web map support**: show waystones on BlueMap, Dynmap, squaremap or Pl3xMap, so discovery stays organic.
- 🔌 **Extensive integrations**: PlaceholderAPI, Plan, WorldGuard and the map plugins above.
- 🛠️ **Admin tools**: admin menu and commands, audit log, trash with restore, inactive cleanup and statistics.
- 🔄 **Update checker**: checks GitHub for new releases, downloads them and installs on the next restart.
- 👥 **Co-owners**: transfer ownership or let friends manage your waystones through a built-in permission system.
- 🗄️ **External database support**: optional MySQL / MariaDB storage next to SQLite.
- 🎨 **Skin packs**: many more default skins, and an easier way to create and share your own.
- ⚖️ **Balancing options**: optional teleport costs, waystone limits and other ways to shape the experience.
- 🧩 **Menu customization**: change every menu icon in `icons.yml`.
- 🌾 **Folia support**: for 26.2 - 26.3. In beta, not yet tested on massive player counts.
- 🧪 **Automated testing**: tested automatically on seeded paper & folia servers on every update.
- 🐛 **Bug fixes and performance**: exploit and bug fixes from the original, plus performance fixes that hold up at scale.

## 🙏 Credits

Waystones is a fork of Waystone Warps by **Mizarc**. The original idea, the waystone structure, and the foundation of this plugin was theirs. The original copyright notice is kept in the [LICENSE](LICENSE). Thank you so much for your work.

[![Original plugin: Mizarc's Waystone Warps](https://img.shields.io/badge/Original%20plugin-Mizarc%20%E2%80%A2%20Waystone%20Warps-blue?logo=github&logoColor=white)](https://github.com/mizarc/waystone-warps)

Thank you as well to the authors of the plugins Waystones [integrates](#-integrations) with, for making integration easy and for the APIs that let it work side by side with them.

## 📦 Installation

1. Download the latest `.jar` from the [releases tab](https://github.com/storgephobia/waystones/releases).
2. Put it in your server's `plugins` folder.
3. Restart the server.

> **Upgrading:** SQLite databases are backed up automatically when the plugin is upgraded. MySQL users should back up their database first, just to be safe. Database schemas tend to change whenever a feature is added.

### Optional plugins

Each of these switches on by itself when installed:

- [Vault](https://www.spigotmc.org/resources/vault.34315/) with a permissions plugin such as LuckPerms: per-player and per-rank limits, timers and costs, plus money costs.
- [GeyserMC](https://geysermc.org/): menus for Bedrock players.
- [Multiverse-Inventories](https://mvplugins.org/inventories/): limits cross-world teleports to world groups.
- [BlueMap](https://bluemap.bluecolored.de/), [Dynmap](https://www.spigotmc.org/resources/dynmap%C2%AE.274/), [squaremap](https://github.com/jpenilla/squaremap), [Pl3xMap](https://github.com/granny/Pl3xMap), [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/), [Plan](https://www.playeranalytics.net/), [WorldGuard](https://enginehub.org/worldguard) and [Towny](https://github.com/TownyAdvanced/Towny): see [Integrations](#-integrations).

## 🚀 Getting Started

1. **Create a waystone:** place a lodestone on top of a smooth stone block, then right-click the lodestone. A creation menu opens where you name your warp. Once it exists, you get the full set of management options.
2. **Discover waystones:** right-click a waystone built by another player and watch the particles change colour.
3. **Teleport:** right-click with a compass in hand to open a menu of every waystone you have discovered, then click the one you want.

## 🔌 Integrations

Every plugin below is optional. A link is used when its plugin is installed and does nothing when it is not. Each one can be switched off in `config.yml` even when the plugin is present.

> Switches are read at startup, so restart to apply them. The `maps.*` options and `parse_messages` also apply on `/ww reload`.

| Plugin | What it does | Notes |
|--------|--------------|-------|
| [GeyserMC](https://geysermc.org/) / [Floodgate](https://github.com/GeyserMC/Floodgate) | Bedrock players touch-friendly forms instead of chest menus. Highly recommended. | Floodgate is optional. |
| [BlueMap](https://bluemap.bluecolored.de/), [Dynmap](https://www.spigotmc.org/resources/dynmap%C2%AE.274/), [squaremap](https://github.com/jpenilla/squaremap), [Pl3xMap](https://github.com/granny/Pl3xMap) | Shows waystones as markers in a "Waystones" layer on the web map. | Private waystones stay hidden by default. Layer name, icon and which access levels show are set per map. |
| [WorldGuard](https://enginehub.org/worldguard) | Region flags `waystone-use`, `waystone-create` and `waystone-discover`. | All allowed unless a region sets a flag to deny, for example `/rg flag <region> waystone-use deny`. Players with `waystonewarps.bypass.region` ignore the flags. The flags are registered at startup. |
| [Vault](https://www.spigotmc.org/resources/vault.34315/) | Money costs and chat metadata. | |
| [Towny](https://github.com/TownyAdvanced/Towny) | Travel between waystones in the same town is free. | |
| [Multiverse-Inventories](https://mvplugins.org/inventories/) | Limits cross-world waystones to world groups. | |
| [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) | Adds `%waystones_owned%`, `%waystones_limit%`, `%waystones_owned_remaining%`, `%waystones_discovered%`, `%waystones_teleports%`, `%waystones_total%`, `%waystones_total_teleports%` and `%waystones_most_used%` for other plugins. | With `parse_messages` on, the same `%waystones_*%` placeholders also work in this plugin's own messages (language files, skin text), even without PlaceholderAPI installed. Holograms and console messages get none. Text typed by players is never parsed. |
| [Plan](https://www.playeranalytics.net/) | Adds a "Waystones" tab with per-player and server data. | The top lists show PUBLIC and GLOBAL waystones only. |

## 🔑 Permissions

<details open>
<summary><strong>Players</strong></summary>

| Permission node | Description |
|-----------------|-------------|
| `waystonewarps.teleport` | Allows teleportation. |
| `waystonewarps.teleport.interworld` | Allows teleportation between different worlds. Given to everyone by default; deny it to keep players in their own world. |
| `waystonewarps.teleport.interworldgroup` | Allows teleportation between different worlds of the same world group. Requires [Multiverse-Inventories](https://mvplugins.org/inventories/). Given to everyone by default. |
| `waystonewarps.teleport.pets` | Lets tame pets, leashed mobs and the mount being ridden follow a teleport (when `teleport_pets` is on). Given to everyone by default. |
| `waystonewarps.create` | Allows the creation of warps. |
| `waystonewarps.discover` | Allows the discovery of warps. |
| `waystonewarps.command.warpmenu` | Allows the warpmenu command, which opens the menu for teleporting to warps. |

</details>

<details>
<summary><strong>Bypass</strong></summary>

| Permission node | Description |
|-----------------|-------------|
| `waystonewarps.bypass.open_menu` | Allows access to open the management menu. |
| `waystonewarps.bypass.access_control` | Allows access to change the access control. |
| `waystonewarps.bypass.manage_players` | Allows access to manage players. |
| `waystonewarps.bypass.rename` | Allows access to rename the waystone. |
| `waystonewarps.bypass.icon` | Allows access to change the waystone icon. |
| `waystonewarps.bypass.relocate` | Allows access to relocate the waystone. |
| `waystonewarps.bypass.break` | Allows breaking any waystone regardless of ownership. |
| `waystonewarps.bypass.private_access` | Allows access to private waystones without being whitelisted. |
| `waystonewarps.bypass.cost` | Allows teleporting without paying waystone costs. |
| `waystonewarps.bypass.region` | Allows ignoring the WorldGuard waystone flags. |

</details>

<details>
<summary><strong>Admin</strong></summary>

| Permission node | Description |
|-----------------|-------------|
| `waystonewarps.admin.reload` | Allows the reload command. |
| `waystonewarps.admin.update` | Allows `/ww update` and tells the player about new releases when they join. |
| `waystonewarps.admin.global_warp` | Allows setting a waystone to global access level. |
| `waystonewarps.admin.manage_groups` | Allows managing global warp groups. |
| `waystonewarps.admin.invalids.list` | Allows the list command for invalid waystones. |
| `waystonewarps.admin.invalids.remove` | Allows the remove command for invalid waystones. |
| `waystonewarps.admin.invalids.removeall` | Allows the removeall command for invalid waystones. |
| `waystonewarps.admin.waystones.list` | Allows `/ww waystones list`, `near`, `inactive`, `status` and `menu` (the admin waystone menu, which also needs the nodes below for its buttons). |
| `waystonewarps.admin.waystones.teleport` | Allows `/ww waystones tp` and the Teleport button of the admin menu. |
| `waystonewarps.admin.waystones.transfer` | Allows `/ww waystones transfer` and the Transfer button of the admin menu. |
| `waystonewarps.admin.waystones.delete` | Allows `/ww waystones delete` and the Delete button of the admin menu. |
| `waystonewarps.admin.waystones.log` | Allows `/ww waystones log [player\|id] [count]`, the audit log of waystone changes. |
| `waystonewarps.admin.waystones.restore` | Allows `/ww waystones trash [player]` and `/ww waystones restore <id> [force]` (`force` restores even over a build), the "Deleted waystones" view of the admin menu, listing and restoring deleted waystones (see `soft_delete_days`), and `/ww waystones trash ignore`, which hides the trash from the console reminder printed after startup (see `trash_startup_notice`). |

</details>

### 🎚️ Per-player value overrides

To set warp limits, timers or costs per player instead of using the values from the configuration, use one of the two methods below. Which one applies depends on your permissions plugin: modern plugins such as LuckPerms support metadata, which allows more flexible numeric values, and permission nodes work as a fallback for everything else.

<details>
<summary><strong>Metadata-based</strong></summary>

Make sure a Vault provider is installed, as described under [Installation](#-installation). Each provider has its own way of setting metadata; these examples use LuckPerms, the recommended provider.

```
/lp user <user_name> meta set <limit_name> <desired_number>
/lp group <group_name> meta set <limit_name> <desired_number>
```

| Metadata key | Description |
|--------------|-------------|
| `waystonewarps.warp_limit` | How many waystones a player can create. |
| `waystonewarps.teleport_cost` | How much it costs to teleport. |
| `waystonewarps.teleport_timer` | How long the teleport countdown takes. |
| `waystonewarps.teleport_cooldown` | How long a player must wait between teleports. |
</details>

<details>
<summary><strong>Permission-based</strong></summary>

Used when no metadata provider is available. If a metadata provider is present, these values are ignored.

| Permission node | Description |
|-----------------|-------------|
| `waystonewarps.warp_limit.<number>` | Sets a player's waystone creation limit, for example `waystonewarps.warp_limit.4`. Highest matching value wins. |
| `waystonewarps.warp_limit.*` | Allows unlimited waystone creation. |
| `waystonewarps.teleport_cost.<number>` | Sets a player's teleport cost multiplier, for example `waystonewarps.teleport_cost.0.5` for half price. Lowest matching value wins. |
| `waystonewarps.teleport_cost.*` | Allows free teleportation (zero cost). |
| `waystonewarps.teleport_timer.<number>` | Sets a player's teleport timer in seconds, for example `waystonewarps.teleport_timer.3` for a 3-second timer. Lowest matching value wins. |
| `waystonewarps.teleport_timer.*` | Allows instant teleportation (zero timer). |
| `waystonewarps.teleport_cooldown.<number>` | Sets a player's teleport cooldown in seconds, for example `waystonewarps.teleport_cooldown.20` for a 20-second cooldown. Lowest matching value wins. |
| `waystonewarps.teleport_cooldown.*` | Removes the teleport cooldown (zero cooldown). |
</details>

## 🔨 Building from Source

**Requirements:** Java JDK 25 or newer, and Git.

```bash
git clone https://github.com/storgephobia/waystones.git
cd waystones/
./gradlew build
```

The compiled `.jar` is in the `build/libs` folder.

## 📋 Disclosures

- **AI assistance:** this fork is heavily AI assisted, but backed by extensive cross-checking and over 1,300 unit tests. Each release is automatically checked on a real Paper and Folia server, alongside SQL and migration tests. You can check the actions tab for testing results and workflows.
- **Usage statistics:** the plugin sends anonymous numbers to [bStats](https://bstats.org/plugin/bukkit/Waystones/35925) (plugin id 35925): database type, generic server information, which integrations are active, whether Bedrock forms are active, and how many waystones exist. No player data is sent. Switch it off with `metrics.enabled: false` in `config.yml`.

## 💬 Support

Found a bug, crash or unexpected behaviour? Please [open an issue](https://github.com/storgephobia/waystones/issues) in this repository.

## 📄 License

Waystones is released under the permissive [MIT license](LICENSE).
