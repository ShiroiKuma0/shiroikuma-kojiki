<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="120" alt="白い熊 考直 icon" />

# 白い熊 考直

**DNS + firewall + WireGuard VPN for Android — rebuilt in black and yellow, with eyes on every snoop.**

A fork of [RethinkDNS](https://github.com/celzero/rethink-app) with **major additions**: Global WireGuard (the whole phone behind one profile, failing closed, with automatic failover), self-healing DNS (a watchdog + a patched engine), connections that recover instead of dying when a DNS mapping ages out, per-app time-ordered logs, an on-device Snooping panel, a per-app Roaming toggle and bypasses that can be limited to one network, per-app notes and app groups, frozen apps that keep their rules, a fully configurable UI theme + global font, portable category-based Export/Import that can be driven from outside the app, honest WireGuard status, switchable diagnostics, and external automation intents — including a guard that lets a companion app check the internet and cure a wedged VPN.

Installs **side-by-side** with RethinkDNS (app id `shiroikuma.kojiki`).

**📥 Latest release: [`0.5.9+011`](https://github.com/ShiroiKuma0/shiroikuma-kojiki/releases/latest)** — [all releases & APK downloads »](https://github.com/ShiroiKuma0/shiroikuma-kojiki/releases)

</div>

---

## 🛡️ Global WireGuard
Hiding the DNS questions is not enough: the host name and address of every connection stay readable to whoever runs the network. One switch on the home screen sends **every app in the tunnel through one WireGuard profile** — the nearest one, or a location you hold — and **nothing ever falls back to direct**: if the profile is down, traffic and lookups are blocked until you tap “Go direct” yourself. A watch tells a dead profile from a bad line by testing through the profile and directly, side by side; a dead one is replaced by the next-nearest that works — and left again for the nearest once that responds and the phone is quiet — and when none does the phone says so with a notification. Apps with a profile of their own keep it and fall to the global one when theirs fails. Fly to another country and the phone notices where the network is (a geo lookup outside the tunnel — no SIM, no GPS needed), offers the nearest profile with one tap, and moves to it by itself when nothing is held. A **Speed card** beside it measures the line against the profile in interleaved rounds, so you can see what the protection costs — and admits it when the line is too unstable to say. A profile whose address the usual test server turns away is measured from a second one, and the card says so; a tap folds the card to one line.

---

## 🩺 Self-healing DNS
Stock RethinkDNS could lose DNS for the whole device every few minutes: its engine pools DoH connections for 3 minutes while resolvers like Quad9 close idle ones after ≤30 seconds — so every quiet spell filled the pool with dead connections that queries then hung and died on. The fork fixes the engine (a 10-second pool + HTTP/2 PING health-checks, so dead connections are evicted before a query ever rides one) **and** adds a DNS watchdog beneath it: on a burst of upstream failures it recycles the full Go tunnel automatically; if the wedge returns right after, it fails DNS over to a spare resolver for 15 minutes and then goes back to the one you chose (waiting longer each time it relapses) — each action announced by a notification. It also notices the quiet kind of wedge, where questions go out and simply never come back: half a minute of that and the engine is recycled. Validated on-device: zero wedge failures in worst-case traffic on the same resolver that previously failed all day.

And when you press **STOP**, the VPN stops — with a progress box if it takes more than a moment — instead of being rebuilt behind your back by the next network change.

---

## ☎️ Real addresses where an app needs them
With per-name stand-in addresses on, an app that compares the address it looked up with one its server names by itself breaks — a SIP phone app drops every outgoing call after ten seconds. A rule gives one name, for every app or only for the apps you list, its real addresses back; every other lookup keeps its stand-in, the firewall still knows the name behind the connection, and the app stays on its WireGuard profile.

---

## 🧭 Excluded apps that still resolve
On some phones (notably Huawei/EMUI), an app you fully *exclude* from the VPN has its DNS misrouted by the OS to the VPN's DNS server — which an excluded app can't reach — so it silently loses name resolution and its connectivity gets throttled. The fork advertises a real fallback resolver alongside the in-tunnel one: in-tunnel apps stay on the DoH (no leak), while an excluded app reaches the real resolver directly and resolves normally. Exclude an app and it stays excluded — without breaking its DNS.

---

## 🏠 Your own LAN, off the tunnel
A VPN that routes `0.0.0.0/0` swallows the local network too: with the phone and the PC on the same WiFi, every byte between them still went out to a WireGuard hub on the internet and back — **0.67 MB/s**, both legs sharing the one home uplink. Stock has a switch for this (*Do not route Private IPs*), but it subtracts **every** private range at once, which strands the WireGuard overlay the phone's own path home rides on: turn it on as shipped and the phone goes unreachable the moment you leave the house. The fork pins that overlay back into the tunnel while everything else private leaves by the real interface — so the LAN is direct **and** the way home survives. Across the room: **0.67 MB/s → roughly 2–8 up and 13–23 down**, with nothing to remember before you walk out the door.

---

## 🔌 Connections that recover instead of dying
With advanced DNS filtering on, every answer gets a synthetic address so a connection can still be tied to the domain behind it. Stock forgets what that address means sooner than the app stops using it — and then drops the connection, before the firewall sees it, so nothing is logged and nothing explains it. Apps fail intermittently and work the instant the VPN is switched off. The fork re-resolves the domain instead: it consults the probable mapping stock computes and throws away, and the day of expired mappings stock keeps but never reads, then dials the current addresses. If there is genuinely nothing left to dial, the flow still reaches the firewall, so the block is attributed, logged, and decided by your rules rather than disappearing. Blocking is untouched — a blocklisted or rule-blocked domain stays blocked through the recovered path.

A restart is the harsher version of the same problem: the engine keeps those mappings in memory only, so every update, crash or force-stop throws them all away while apps still hold the old addresses. Stock dials each one as if it were real and waits about 20 seconds for nothing — after one install the engine logged over a thousand such misses, several for each stuck connection, and most apps stayed offline for about five minutes. The fork turns such a connection down at once, so the app looks the name up again and is back within seconds.

---

## 📶 A VPN that stays up, and comes back
Stock restarts the VPN whenever the network disappears and again when it returns, and every restart costs every app its connections. An access point that shuffles the phone between its radios does that several times a minute. The fork holds a loss for 15 seconds: a network that is back in time restarts nothing. After a reboot, or whenever the process is started again, the app checks for five minutes whether the VPN is wanted and missing, and starts it — and each step of that is written down under Diagnostics, so a VPN that stayed down has a reason on record.

---

## 😴 WireGuard that wakes with the phone
While a phone dozes, the stock engine's clock stands still. After the sleep it takes its WireGuard session for a fresh one, although the other end discarded it minutes ago — so the first packets vanish and the tunnel needs 15 seconds or more to answer. The fork builds the engine on a clock that counts the sleep, as the official WireGuard app does: the tunnel shakes hands before the first packet and answers at once.

---

## 🇯🇵 All of it in Japanese
Upstream's Japanese translation covers less than half of the app. The fork translates the rest — 739 upstream strings — and every string of its own, colour roles, help dialog and notifications included, in one wording that prefers kanji terms to katakana: 規則, 遮断, 記録, 端末, 書き出し.

---

## 🎯 One WireGuard profile, one app, one network
Binding an app to a full-tunnel profile sends everything it does through the tunnel — and with Lockdown on, cuts it off whenever the tunnel is down. In the fork a binding can carry a list of destinations: “this app uses this profile only for `10.9.0.0/24`”. Connections to those addresses go through WireGuard; everything else of the app, its DNS included, leaves as if it were not bound at all, tunnel up or down. One profile and one key can then be a full tunnel for one app and a private line to a single network for another.

---

## 🔀 An app on a WireGuard profile in one tap — or only some of its tabs
Every WireGuard profile card lists its apps, each with a switch and a line that says where the app's traffic really goes: through the profile, directly because the profile is off, or blocked by Lockdown. A switched-off app stays on the list, a switch cuts the app's open connections so the change holds from the next request, and a switch that would leave an app blocked asks first. The same switch is an intent (`SET_WG_APP`) for automation.

Each profile can also open a **local proxy** on the phone (HTTP CONNECT on 127.0.0.1, with a password): what an app sends to it leaves through that profile and nowhere else, names are resolved inside the tunnel, and with the profile off the port simply refuses. It is the door a browser needs to send some tabs through a VPN and the rest not.

---

## 🌳 Ninety WireGuard profiles, kept in order — and off until needed
The WireGuard page is a tree: groups and subgroups you fold, drag and switch — one tap turns a whole country or continent on or off. Most profiles can stay off: an app that may use a profile's local proxy asks for it, the profile is turned on within a second and turned off again after ten idle minutes. Compare measures the profiles through their own tunnels, nearest first, turning each on only for its test, and sorts them by speed while you watch. And the engine holds all ninety 0.6 s after it starts, where stock needed two seconds for each.

---

## 🆕 A new phone that works with everything blocked
A fresh install starts strict: nothing passes while the device is locked, from an unknown source, past the DNS, from a newly installed app, or over port 80. So that the phone still works, a shield in the apps view lists the handful of system parts a phone cannot do without — push, the network stack, the download manager, the store, location, the system itself — each with the rule it gets and the reason, and sets them in one tap. Apps that are not installed yet get their rule the moment they are. And if “Block any app not in use” is wanted but its accessibility permission is missing, the app says so when opened and takes you to the setting.

---

## 🕰️ Every app's own log, with times
An app's page tells you *what it contacted most*. It could not tell you *what it contacted at 21:04* — the aggregates carry counts, not clocks, and the sparse entries hide under the busy ones. A **Connection log** row now opens the full Network or DNS log already filtered to that app, every row with its timestamp, its rule and its details sheet. The same filter behind tapping an app's icon in the log — which, it turned out, had never actually filtered the merged view.

---

## 🕵️ Snooping panel
A dedicated panel that watches DNS traffic **on the device itself** and surfaces which apps are phoning home to trackers and telemetry — classified in three tiers against the local blocklists, with per-domain **tags/categories** you create and assign yourself. Tap an app icon to filter the panel to that app, long-press to open it, sort and filter every which way, and cut a snoop off with one tap. Detection runs **independently of DNS logging** — turning query logs off does not blind it.

---

## 📝 Notes and groups on every app
Firewall rules say *what*; they can never say *why*. Every row in the apps view gets a **free-text note** — “do not exclude, DNS dies on this phone”, “needed for Hikvision” — shown inline on the row itself and edited in one tap, with a blank note deleting itself.

Rows also carry **groups** (profiles): named sets of apps shown as pills. Tap a pill to filter the list to that group, long-press to drop the app from it, “+” to add. And because the bulk-rule toolbar acts on whatever the filter selects, filtering to a group aims the entire toolbar at it — **one tap on a pill, one on “block on metered”, and the whole group is done.**

The note is the same one the app's own detail page shows — one note per app, edited from wherever you happen to be. Groups are keyed by package name; a note is set aside when its app is uninstalled and comes back when it returns, so both survive reinstalls and travel in Export/Import. Even the uid-only rows (root, `SYSTEM`, and any traffic no package accounts for — reachable through a **Non-app** filter) can be annotated; those are carried across devices with a ⚠ marker telling you to re-check them, never silently trusted.

The pill row under the search field is **yours to arrange**: any filter — firewall state, installed/system/non-app, a category, one of your groups, or **apps that carry a note** — can sit in it, in the order you choose, with the rest hidden. Hold a pill and move it to reorder; hold and release for its menu. Filtering to a group or to your annotated apps also aims the bulk-rule toolbar at exactly those rows.

---

## 🧊 Frozen apps keep their rules
Freeze an app with 白い熊 応用管理 and Android hides it — and stock RethinkDNS, which never asks for hidden apps, takes that for an uninstall: the row and every rule on it are deleted, and unfreezing the app greets you with a “new app installed” prompt. Here a frozen app keeps its row, its uid and all its rules for as long as it sleeps, and wakes without a word. The list shows it as **`· hidden`**, **`· suspended`** or **`· disabled`**, dimmed, and a **Hidden / frozen** filter lists exactly those apps — with the bulk toolbar aimed at them, should you want one rule for everything that is frozen.

---

## 🔢 An app list you can actually read
Every row leads its id line with the **uid** — `10050 · yqtrack.app` — the number adb, the connection logs and every firewall rule actually speak in; the uid-only rows, which have no package id to print, finally show something instead of a blank line. And the list **sorts**: by app name, package id, uid, or data used, ascending or descending, from a glyph beside the filter icon — tap the marked key again to reverse it. Your choice sticks between visits, and the fast-scroll bubble follows the key you picked instead of always showing a letter. Pull the list down and it is refreshed in full, there and then.

---

## ☝️ A rule in one tap — and a toolbar that cannot rewrite your firewall
Every app row carries four outlined icons above its Wi-Fi / data / roaming toggles — **Exclude, Bypass Universal, Bypass DNS & Firewall, Isolate**. The lit one is the app's rule; one tap sets another, a tap on the lit one clears it, a long press opens the firewall's own help page, which shows the same icon row at its top. Upstream's toolbar there applied a rule to *every app the list showed* — one stray tap rewrote the firewall; it is gone. `APP-RULES-shiroikuma.md` records which apps have an unusual rule and why.

---

## 🔎 One way to narrow every list
Every list that can be narrowed — the apps, the DNS and network logs, each app's own logs, custom rules, events, the snooping panel, the console log, a WireGuard profile's apps, the blocklists — has the same head: a search field that says **how many of how many** it shows, a “✕ All” pill that clears every filter, and a **share bar** of the list's exclusive states (allowed, blocked, bypassed, excluded, isolated…) whose segments are as wide as their counts — tap one to see only those. Below it one row says what is on; the fold-under holds the rest, group by group. Chips you use most can be dragged into the row and stay there, with a short buzz when a held chip comes loose. **族** shows only the 白い熊 sister apps. Every colour and size is a setting on the 白い熊 考直 UI page.

---

## 🧬 Shared uids, said out loud
A firewall rule cannot name an app: Android hands the network stack a **uid**, so packages sharing one — a dozen `com.huawei.*` services under uid 1000, say — are a single principal that no rule can tell apart. Stock shows them as ordinary separate rows and only mentions it once you are already applying a rule. Here every such row is marked **`×11`** on its id line, both per-app confirmations explain *why* one tap moves eleven apps (and point at the one axis that does discriminate below a uid — per-app domain and IP rules), and the bulk toolbar names the apps a rule will reach **outside** your current filter because they share a uid with something inside it.

---

## 📖 The firewall explains itself
**Bypass DNS & Firewall**, **Bypass Universal**, **Exclude** — three buttons whose differences decide whether an app is filtered, exempt, or gone from the tunnel altogether. Stock explains them with a single white tooltip, on one of the three, that flashes one sentence and vanishes. Long-press any of them here — on an app’s own screen, or on the bulk toolbar that applies them to a whole filtered set — and you get the real answer: a paragraph per button, then a rule-by-rule table of exactly what each one waives, read straight off the firewall’s decision order rather than off the labels. It settles the question the UI never answered: **both** bypasses drop “block when app is not in use” *and* “block when device is locked”. And a bypassed app no longer looks switched off: its WiFi and mobile-data toggles stay lit — a bypass sets both to allowed — each wearing the badge of the bypass that is on, so the list itself tells you which one an app has.

---

## 🌍 Roaming, per app — and a bypass on one network only
Every app has a third toggle beside WiFi and mobile data: **Roaming**. Off means no network and no DNS while the phone's data leaves over a roaming mobile network — under every status, bypassed and excluded apps included. An excluded app is taken back into the tunnel while data roams, and the VPN restarts by itself when roaming starts or ends. A bypass also survives the WiFi and data toggles now, so an app can be bypassed on WiFi and blocked on mobile data; DNS lookups are refused on the blocked network too.

---

## 🎨 白い熊 考直 UI
A **default “Custom” theme** with every colour user-configurable via full-ARGB pickers (background, accent, text) plus a **global font** — family, weight, and size — applied app-wide at runtime: dialogs, bottom sheets, toasts, the start button, log tables, everything. Ships seeded with 白い熊’s black `#000000` / pure-yellow `#FFFF00` look, matching the black-and-yellow launcher icon. Every colour is a **role** — 144 of them in 16 areas, each with its own swatch — laid over the whole app at run time, so upstream’s screens follow them too. Buttons are outlined pills, switches outlined with a dot, menus rows of pills with icons coloured by what they do, and the UI page folds into sections with a draggable chip index.

---

## 🗂️ Pages you can find your way in
One tab bar on every screen that has tabs: a line that wraps the active one, with coloured icons, never a filled slab. The page of an app has three of them — **Rules**, **Logs**, **Statistics** — under a head that stays in view, so an app's own log is one tap away instead of on another screen, and the page opens where you left it. The sheet of a DNS query or a connection sets its facts in two columns and lets you choose **No rule**, **Block** or **Trust** directly instead of cycling through them.

---

## 💾 Its own file and share dialogs
Saving, opening and choosing a directory happen in **one black-and-yellow file dialog** that fills nearly the whole screen: a path you can tap or type, five looks, four orders, and a search by words, tags or regular expression, narrowed by kind, year and tag. Sharing has **its own dialog** too: the apps as pills you drag into your own order, rename, recolour or hide, and **direct targets** — one chat, one paired device — so a log lands where you want it in one tap. Android’s picker stays as the fallback where the access to all files is missing.

---

## 📦 Export / Import
A category-based, all-JSON-in-a-ZIP Export/Import that **replaces** the stock backup/restore — ten independent categories (app settings, appearance + fonts, snoop tags, firewall apps/domains/IPs, WireGuard, blocklist selection, DNS endpoints, proxies). Portable by construction: per-app rules key on **package name**, not uid, so an export survives reinstalls and fresh devices; rules for not-yet-installed apps park and apply automatically on install — and the install-time notification names the rule the app actually got, rather than stock’s unconditional “blocked”. The WireGuard category carries each tunnel’s full config, flags and bound apps — read as the plain-text files upstream now writes, so a restore on a new phone brings the tunnel with it. Lives at the top of the 白い熊 考直 UI page.

---

## 🔒 Honest WireGuard status
Stock Rethink reads a tunnel as “Failing” even while traffic flows through it. The fork checks what the tunnel is actually doing — on the config list, the detail screen, **and the home Proxy card** — so the status you read is the status you have. Each tunnel also gains a standard wg-quick **`.conf` export** button, making configs portable across installs and keystores.

---

## 🤖 Automation, and a backup that survives a wiped phone
External tools (Tasker, adb, companion apps) can drive the app by intent: set a **per-app firewall rule**, **enable/disable a WireGuard tunnel**, ask for the **VPN's health** (tunnel, DNS answers, resolver, WireGuard handshakes) and **restart the engine, stop or start the VPN** — each answered once it has actually happened, so a watchdog app can probe the internet itself and cure a wedge step by step — or run a **headless backup** that exports the chosen categories with no UI at all — reporting live progress in real counts, saying which categories start ticked so a remote picker never has to guess, and replying with the written path and byte size. It can be **cancelled mid-run**: the export unwinds at the next category boundary and deletes its half-written archive, leaving the backup directory exactly as it found it.

One switch decides whether any of them needs a shared token: off, they all work without one. **The backup side works without it either way** — because a token you pasted into another app is exactly what a factory reset destroys, and restoring a wiped phone is the one moment you need this most. In its place the app answers a **data door** that identifies who is calling: an exact package name, the uid the kernel reports, and a pinned signing certificate. A companion backup app can hand over an open file and have 考直 write its whole configuration into it — every firewall rule, WireGuard tunnel, note and DNS endpoint — then hand the same file back on a fresh install and get the phone's filtering back without a single tap. Rules for apps that are not installed yet simply wait for them.

---

## 🚗 The car, without leaving the VPN
Wireless Android Auto needs a socket bound to the car’s own Wi-Fi, and Android refuses that to any app inside a VPN — which is why Android Auto apps are normally excluded from one, with all their traffic outside it. Here 白い熊 車 can stay inside: kojiki, whose own traffic is outside its tunnel, **joins the car’s Wi-Fi for it and carries the connection** through a door on `127.0.0.1`, open only to that one app (name, uid and pinned signing certificate). The stream stays encrypted end to end between the app and the car, and no other app gains a way around the VPN.

---

## 🖥️ The whole screen, unfolded
Upstream caps the app's content at 600dp and centres it, which suits a tablet and wastes a foldable: unfolded, a tri-fold is wide enough that every screen became a narrow column between black bars. The fork drops that cap — and the two further 720dp caps the home screen carries in its own layout — so the cards, the list and the controls use the width the device actually has. Dialogs and sheets stay deliberately inset, because a dialog that spans a tri-fold is worse, not better.

---

## 🩻 Diagnostics, off until you want them
A **Diagnostics** section on the 白い熊 考直 UI page puts every fork diagnostic behind its own switch — all off by default, and off means nothing is recorded and nothing runs. Turn one on and it keeps a capped, timestamped trace you can read on the page or pull with adb: **screen leaks** (closed screens still held in memory, with a one-shot heap dump), **VPN restarts** (every engine start and stop with its reason, and how many connections still aim at addresses from before the restart), the **DNS watchdog**'s failures and actions, **WireGuard health** per tunnel, and **thread dumps** written whenever the app stalls, so the next mystery outage leaves evidence. Stored traces can be exported to a directory you pick or purged in one go. The first of them has already paid for itself: it found the theme code holding every screen ever opened in memory. An **engine log** with a two-minute translation probe does the same for the network engine itself — it is how a wrong question section in the engine's made-up IPv6 answers was caught, a fault that made pages stall for tens of seconds.

---

## Built on RethinkDNS
A fork of [celzero/rethink-app](https://github.com/celzero/rethink-app) (app id `shiroikuma.kojiki`, so it coexists with the official build). All the heavy lifting — the userspace WireGuard engine, the OpenSnitch-style firewall, the DNS-over-HTTPS/TLS/DNSCrypt client — is RethinkDNS and its [firestack](https://github.com/celzero/firestack) data plane; this fork tracks upstream’s released tags (currently `v0.5.9`), shipping the tag’s pinned engine with ten fork patches on top. They fix the DoH idle-pool wedge (offered upstream as [firestack#241](https://github.com/celzero/firestack/issues/241), and since **partly adopted** — upstream now shortens the pool to 30 s, but adds no HTTP/2 PING health-checks, so the fork keeps its own 10 s + PING patch); recover a connection whose DNS mapping has aged out instead of dropping it unlogged ([firestack#252](https://github.com/celzero/firestack/issues/252)); turn down at once a connection to a stand-in address left over from before a restart ([firestack#256](https://github.com/celzero/firestack/issues/256)); give an IPv6 stand-in connection an IPv4 way out (two patches, [firestack#259](https://github.com/celzero/firestack/issues/259)); refuse a blocked DNS-over-TLS probe at once instead of stalling it ([firestack#260](https://github.com/celzero/firestack/issues/260)); answer a made-up IPv6 lookup with the question that was asked ([firestack#258](https://github.com/celzero/firestack/issues/258)); accept a local proxy's password also from the header a plain client sends (upstream has since adopted the main part of this fix); answer a lookup with its real addresses where a rule asks for that; and make the engine count the time the phone slept, so WireGuard renews a stale session before the first packet. The code remains under Apache-2.0.

## Building
```bash
git clone https://github.com/ShiroiKuma0/shiroikuma-kojiki.git
cd shiroikuma-kojiki
# needs JDK 21 and an Android SDK (sdk.dir in local.properties)
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./gradlew buildFoss
```
`buildFoss` assembles the signed, de-Googled `fdroidFullRelease` variant and copies the arm64-v8a APK to `~/tmp/`. Signing credentials go in a gitignored `keystore.properties`; without them the build is unsigned.
