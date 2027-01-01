# Changelog — 白い熊 考直

Everything built on top of stock [RethinkDNS](https://github.com/celzero/rethink-app). Current base: the **`v0.5.9`** upstream tag with its pinned firestack engine (`390ee9e6a7`) plus the fork’s DoH idle-pool, ALG stale-mapping, orphaned-ALG, IPv4-fallback, DoT-refusal, DNS64-question, proxy-credentials and real-address patches, and a Go runtime that counts the time the phone slept.

## 0.5.9+011 — 2026-12-31

### 白い熊 考直

- **The editor of a share pill** offers eight colours; violet is gone. A pill that has it keeps it.
- **Direct targets show for every report**, with a file or with text only: the target gets the file or the text, never the mail address. Only the blank mail from the About page has none.

## 0.5.9+010 — 2026-12-31

### 白い熊 考直

- **“✕ All” beside the fold button** clears every filter; it shows from two filters on and does not scroll with them. The ✕ in the search field now empties the text only, and nothing else stands there that clears filters.
- **Opposite filters flip on a tap**: installed and system apps, allowed and blocked in the network log and the snooping panel, on this profile and not on it. A tap on the one that is on switches to the other; its ✕ or “All” switches it off.
- **The access to all files is asked for when you open the app**, as long as it is missing: “Grant” opens Android’s page for it, “Not now” leaves it until the next start. The section “File dialog” of the 白い熊 考直 UI page shows whether it is granted.

## 0.5.9+009 — 2026-12-31

### 白い熊 考直

**Our own share dialog in the place of Android’s sheet**, wherever the app shares something: the bug report, the console log, the log of a connection, the support mail.

- Every app that takes what is shared is a pill with its icon and name; two columns on a wide screen.
- **Hold and move** a pill to set the order; it is kept and travels in the export of the appearance. **Hold and let go** opens a menu: edit, to the top, to the bottom, reset the order, hide this app.
- **Direct targets**: a destination inside another app of ours, such as a paired device of 白い熊 魔法絨毯, can stand in the list as a pill of its own, with the picture that app gives it, and be edited and removed. A mail that already has its receiver shows none. “Add…”, always the last pill, adds one and brings hidden apps back.
- **Every pill can be edited**: its name, its icon (its own, one of 25 glyphs, the icon of any installed app or a picture of your own), its colour, and whether frame and text take the colour too; for a direct target also where it leads. A preview shows the pill as it will look, “Reset” puts it back. A protected contact is shown in the editor before anything of it is kept.
- **The file dialog**: on a screen that is not fully unfolded, the head, the path and the storage bar make room while the filters of a search are open; “How to search” by name says what it finds in three sentences.
- **Lines that scroll sideways** end at their own edge and no longer run over the buttons beside them.
- **The colour picker** has swatches, sliders for red, green, blue and opacity with their values, and a hex field to type in, all following each other; in the editor of a pill the preview is the pill itself.
- Thirteen new colours on the 白い熊 考直 UI page, section “Share dialog”. All new texts are in Japanese too.

## 0.5.9+008 — 2026-12-31

### 白い熊 考直

**One file dialog for every disk operation.** Saving a file, opening one and choosing a directory no longer show Android’s picker: export, import and the export directory, the WireGuard profile’s export and import, the import of rules, a font, the export of the traces. Android’s picker remains only where the access to all files is missing.

- **Nearly the whole screen**, in black and yellow: what is asked and what for, the path as steps that can be tapped, the storage with what is free, the list, and Cancel beside the operation. A long press on the path lets one be typed; its first step opens the storages and the directories used last.
- **Five looks** (columns, list, compact, tiles, large tiles), four orders, hidden files on or off; all three are remembered.
- **Search** in the open directory and everything below it: by words of the name, by tags, or by a regular expression, with “How to search” explaining each. What is found is narrowed by kind, code, year and tag in the usual filter look.
- **Saving over a file asks first**, with a red “Replace”. A new directory can be made on the way.
- On the 白い熊 考直 UI page a section “File dialog” holds its colours and the tag list, an Org file in which the search finds a tag by its other words.
- Folding the phone while the dialog is open loses nothing: neither the choice, nor the ticked categories of an export, nor the profile being exported.
- A WireGuard profile whose file name contains “%” is imported under its right name.
- All new texts are in Japanese too.

## 0.5.9+007 — 2026-12-30

### 白い熊 考直

**The pages that still showed upstream’s design are redrawn in black and yellow.**

- **One tab bar everywhere**: a line that wraps the active tab, with coloured icons, never filled — on the logs, the DNS settings, the rules, WireGuard, the blocklists, the statistics and the automation page.
- **The page of an app has three tabs** below a head that stays in view: **Rules**, **Logs** and **Statistics**; it opens on the tab used last. Networks and rules are small pills: the active ones have a thick frame, and each icon keeps its colour. A tap on “No rule” takes a rule off and leaves the blocks of the single networks. The app’s log is now inside its page. Each block of the statistics has its own colour and icon.
- **Sheets have a frame** and stand a little off the screen’s edges. In the sheets of a DNS query and of a connection the facts stand in two columns, and a rule is chosen directly: No rule, Block or Trust. The engine’s raw line is behind “Technical details”.
- **WireGuard**: a profile’s head takes two lines, with its switch in one column with those of its apps; the number in brackets and the second count of the apps are gone. “Add ›” beside “Select ›” opens the menu Create, Scan QR code, Import, Delete all, in the place of the floating button.
- **Configure** begins with a section “白い熊 考直”, whose one row opens the 白い熊 考直 UI page. Below it are three groups — Protection & Routing, Activity, System — with tighter rows and a coloured icon on each. Apps and Logs are no longer repeated there; they are in the bottom bar.
- **Logs**: the day of the first row in sight is a small badge beside the fold button, no longer a pill over the rows; “allowed” is green. The console log is a round button.
- **Emoji are drawn as coloured line icons**; a long tap on them in a log row says what they mean. Country flags stay.
- **Icons show at full strength**, arrows are yellow, and descriptions are dim gold.
- 25 new colours on the 白い熊 考直 UI page. All new texts are in Japanese too, including “Allow for 15 minutes”, which had none.

## 0.5.9+005 — 2026-12-30

### 白い熊 考直

- **Pull the apps list down to refresh it.** The disc turns until the refresh is really over, and only then does the app say that the list is re-synced. When the filter panel is unfolded but scrolled away, the pull brings it back first.
- **“Refresh the app list” in the ⋮ menu does a full refresh.** It did nothing when the list had been refreshed within the last minute, and said “complete” at once either way; it now does the same as the pull.
- **An app listed twice under two uids keeps one rule.** When a refresh dropped the row of the old uid, its rule stayed in memory beside the right one until the next reload. The row that remains keeps its own rule.
- Two new colours on the 白い熊 考直 UI page, under “Filters”: the turning arc and the ground of the disc. Their labels are in Japanese too.

## 0.5.9+004 — 2026-12-27

### 白い熊 考直

- **The local proxies of the WireGuard profiles carry traffic again** (0.5.9+001). Upstream’s new engine no longer connects a proxy server to the profile of the same name by itself, so in 0.5.9+000 every connection through them was refused with “403 Forbidden” — the speed check, Compare, the proxy test, and apps that use a profile’s proxy. The app now connects each server to its profile before the server starts.
- **Global WireGuard goes back only to a nearer profile** (0.5.9+001). After a failover it used to return to the earlier profile wherever that was: in Prague it left Praha for Wien. It now returns only when the earlier profile is nearer than the one in use.
- **Global WireGuard finds its way to the nearest profile** (0.5.9+001). With no location held, a profile that is not the nearest is left for the nearest one while the screen is off and the phone is quiet, after a test that it responds; a notification says so. A profile chosen with “use ›” or from the notification stays until the place changes or it stops responding.
- **The Global WireGuard card marks a profile picked with “use ›”** as “chosen” after its name, as a held one is marked “held” (0.5.9+004).
- **The Speed card folds and clears** (0.5.9+001). A tap on its heading folds it to one line, with the last rates in it; “Clear” removes the last result. Its pills wrap onto a second line where they do not fit.
- **The speed check and Compare say what the test server answered** (0.5.9+002, +003): “the test server asks for a browser check (403)”, “refused this address (403)”, “too many requests from this address (429)”, or the answer itself, instead of “the download did not come”. The trace keeps the status line and the headers that say why.
- **A profile the usual test server turns away is measured from a second one** (0.5.9+003). Cloudflare asks some VPN addresses (Wien, for one) for a browser check, which a speed check cannot pass; that profile is then measured from `cachefly.cachefly.net`, and its line says so. Such a rate is not given as a percentage of the direct line, which was measured elsewhere. For ten minutes further samples of that profile go to the second server at once.
- All new texts are in Japanese too.

## 0.5.9+000 — 2026-12-26

### 白い熊 考直

**Moved onto upstream v0.5.9.** Every fork feature carried over; what had to change on the way:

- **The engine** is upstream’s v0.5.9 pin `390ee9e6a7` (Go 1.27.4) with the fork’s patches on top (branch `kojiki-doh-idle-059`). Upstream now checks a proxy’s password in `Proxy-Authorization` itself; of ours only the fallback to `Authorization` and the trace line remain. The DoH idle-pool fix (10 s and h2 PING) is still ours: upstream keeps 30 s and no PING. The runtime patch that counts the time the phone slept applies unchanged to Go 1.27.4.
- **The fork’s per-profile local proxies survive upstream’s new remote service.** Upstream stops all its remote servers on every start without RPN, and did that with a call that removes every server in the engine — the fork’s local proxies included. It now removes only its own.
- **DNS decisions**: upstream rebuilt the DNS-stage decision; the fork’s refusals — roaming off, blocked on the network in use, and global WireGuard blocked — now go through it with their own names in the trace.
- **Fail open is still inverted upstream**; the fork’s correction stays.
- **Restarts** asked for by the DNS watchdog and the roaming switch go through upstream’s new restart queue.
- **A stop through upstream’s new awaited path** (a restore) is recorded and announced like any other stop.
- **Two new colour roles**, Upload and Download, for upstream’s new data charts.
- **The Rethink name** in upstream’s new texts is replaced by 白い熊 考直 (167 strings, all languages); the fork’s own “based on Rethink” line is kept.
- **Japanese** for the 200 strings new in v0.5.9, in the fork’s terms.
- The fork’s long-tap help on the home screen lost its card for the transfer rate: upstream replaced that card.
- Upstream removed the fast-scroll bubble from the apps list, and with it the fork’s bubble text for the sort key.

### Upstream RethinkDNS v0.5.9

### 👩🏽‍💻 Shuah 1

- *RPN*: Proxy mode; share RPN with other devices on the same Wi-Fi network over SOCKS5 & HTTP proxies.
- *RPN*: Fixes for multi-device account-wide access to RPN purchases; accurate purchase duration labels, and improved recovery on "restore defaults".
- *New*: Run WireGuard, SOCKS5, HTTP, and Orbot proxies at the same time.
- *New*: Per-app routing for SOCKS5, HTTP proxy setups.
- *New*: Drive DNS changes from Tasker, Macrodroid etc from *Configure -> Settings -> Automation -> DNS automation*.
- *New*: Import universal domain and IP rules from plain-text or hosts files (up to 40,000 entries).
- *New*: *Configure -> Network -> Do not route carrier IPs* keeps "Wi-Fi calling" for T-Mobile, Vodafone outside the tunnel.
- *UI*: Colour palette changes.
- *UI*: Quick access to recently blocked apps and domains from the home screen and unblock them.
- *UI*: Show data usage and blocked efficacy in Notification if *Configure -> Settings -> Activity summary* is toggled on.
- *UI*: Redesigned onboarding and *Configure* screen.
- *UI*: A 24-hour time period bandwidth indicator in the Home Screen.
- *Improvement*: Auto-rollback backup/restore on failures; optionally disallow/allow backing up Network & DNS logs.
- *Improvement*: Orbot mode does not auto turn off when Orbot app stops / crashes.
- *Improvement*: Fallback methods for fetching app icons shown in DNS logs.
- *Improvement*: Network engine stability.
- *Improvement*: Reduced CPU use & "Thread" leaks in certain scenarios.
- *Fix*: Captive portal & connectivity checks.
- *Fix*: Enforce global (universal) domain (block/deny) rules in DNS mode.

## 0.5.8+125 — 2026-12-20

### 白い熊 考直

**Car link: the relay now listens where its answer says it does.**

Built on upstream `v0.5.8`. No engine change.

- **Why.** On the first drive with the car link (2026-12-20, Cadillac, 白い熊 車 on “Bypass Universal”) 考直 joined the car’s Wi-Fi three times and 白い熊 車 never got through: each session was released after 2 s with 0 B either way, and not one connection reached the relay. The relay was bound with `InetAddress.getLoopbackAddress()`, which on Android is the IPv6 loopback “::1”, while the answer to `join` — and the contract — name 127.0.0.1. Found and reproduced on the phone by the Kuruma chat.
- **The fix.** The relay is bound to the literal IPv4 loopback. The trace line and `relay_host` now carry the address the socket really has, not a fixed text.
- **A self-check at the join.** Right after the bind 考直 connects once to its own relay port. The trace says “relay door on 127.0.0.1:… is reachable”; if it is not, the join answers `unavailable` and no session is opened — a dead door is seen at the join and not in the car.
- **More lines in Diagnostics → Car link**, since nothing after the relay’s accept has run against a car yet: each connection that comes in, the address and port asked for, how long the connect to the car took (also when it fails), the first bytes in each direction, a byte count every 30 s, and what ended the relayed connection — which side closed, or which exception, while reading or writing.
- An attempt that dies between the connect to the car and the `OK` no longer bars the next attempt of the same session.
- The contract stays version 1; 白い熊 車 needs no change.
- Not yet run against a car.
- No new strings.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+124 — 2026-12-19

### 白い熊 考直

**Real addresses for the names and apps that need them — stand-in addresses stay on for everything else.**

Built on upstream `v0.5.8`. One new engine patch. Builds 0.5.8+123 and +124.

- **Why.** With “Advanced DNS filtering” on, every app is given a stand-in address (100.64.…) for each name it looks up. 白い熊 臨電話 registered at the stand-in of its SIP server. When a call was answered, the server named its route by its real address; the SIP stack found no connection to that address, opened a new one by bare address, and the certificate — issued for the name — failed its check. The ACK never left, and every outgoing call was cut after 10 s. Switching the setting off cured it, for every app at once and at the cost of the exact name on every connection.
- **Real addresses ›** (+123, reworked in +124) — a pill under the switch on Configure → DNS. It holds rules:
  - a name, which also covers every name below it, for every app or only for the apps the rule lists;
  - or apps without a name: every name those apps look up.
- A lookup a rule covers is answered with the real addresses. Nothing else changes: the firewall still ties the connection to the name, the log still shows it, and the app’s traffic takes the same route, WireGuard included.
- **The engine** (patch `fcbbfaec`, “alg: real addresses for a query that asks for them”): a per-query flag; the answer goes out as it came and is recorded all the same, and the addresses handed out that way are remembered, so a connection to one of them is still traced back to its name.
- A rule bound to apps needs the lookup to arrive under the app’s own identity. 臨電話’s does — its SIP stack resolves by itself. An app that asks through Android’s resolver may not be recognised; for such an app the rule has to be for every app.
- +123 had two separate lists, names and apps, either of which was enough. +124 makes them one list of rules and folds the entries of +123 into it: each name, only for the apps that were listed.
- The rules travel with the app-settings export.
- **Diagnostics → VPN restarts** gains two lines, each at most once in ten minutes per name: a lookup that kept its real addresses and by which rule, and a listed name asked by an app its rule does not list.
- Measured on the phone, 2026-12-19: with the rule for `sip.odorik.cz` and “Advanced DNS filtering” on, outgoing calls hold.
- 22 new strings, each with its Japanese.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+122 — 2026-12-19

### 白い熊 考直

**The car link: 白い熊 車 can stay inside the VPN — kojiki joins the car’s Wi-Fi for it and carries the Android Auto connection.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+121 and +122.

- **Why.** 白い熊 車 reaches the car over wireless Android Auto: it joins the car’s own access point and binds a TCP socket to that network. For an app inside a VPN that apps may not step around — kojiki’s — Android refuses that bind, so the car connected only while 白い熊 車 was on Exclude, with everything it sends leaving outside the tunnel. No rule inside the tunnel can lift this (it is not Global WireGuard’s doing), and allowing every app to bypass the VPN was not wanted.
- **The car link** (+121). Kojiki’s own traffic is outside its VPN, so kojiki makes the request for the car’s Wi-Fi and the connection bound to it, and hands 白い熊 車 a door on `127.0.0.1` — loopback never enters the tunnel, so no firewall rule, no “app not in use” and no WireGuard profile touches it. Kojiki carries the bytes as they are; the Android Auto stream stays encrypted between 白い熊 車 and the car.
  - Control: a provider `shiroikuma.kojiki.carlink` with `status`, `join` and `release`. Only 白い熊 車 gets through — by package name, uid and pinned signing certificate; there is no token.
  - `join` waits until the phone has an address on the car’s network and answers the phone’s address, the gateway and the relay’s port; Android’s “connect to device” dialog now names kojiki, once per access point.
  - The relay accepts one line (`<session> <ip> <port>`), connects to that literal IPv4 address on the car’s network only, answers `OK` or `ERR <code> <text>`, and then passes raw bytes both ways.
  - The link ends when it is released, when the connection closes, 90 s after a join that nothing used, when the car’s network is lost, and when the VPN stops. An engine restart or a change of WireGuard profile does not touch it.
  - The Wi-Fi password is never stored and never written to a trace.
  - While 白い熊 車 is on Exclude, nothing changes: it connects by itself as before.
- **Not yet run against a car.** The contract was agreed with 白い熊 車’s side line by line and both halves compile; the first drive decides whether EMUI shows the dialog for kojiki’s background service.
- **Diagnostics → Car link** (off by default, `carlink.txt`): each request to join, what Android answered, the connection carried and why it ended. Two new strings, each with its Japanese.
- **A long tap on the ⋮** at the right of a list’s search row opens the 白い熊 考直 UI page (+122); a short tap opens the menu as before.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+120 — 2026-12-15

### 白い熊 考直

**One filter look for every list that can be narrowed — search with a count, a share bar of the states, one row of what is on — and the firewall help reached from the row icons.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+113 to +120.

- **The filter head** (the black-yellow skill's rule “Filters”, 2026-12-15), one component on every screen that narrows a list:
  - a search field with **found / total** (found in bold), a ✕ that clears every filter (shown only while one is on), and the ⋮ with the screen's own actions;
  - a **share bar** of the exclusive states: one segment per state, as wide as its count, a smallest width for small ones; a tap shows only that state, a tap on the chosen one returns to all; holding a segment shows its name and count;
  - one row: **族** (only the 白い熊 sister apps, recognised by their automation contract), the chips of what is on — or the pinned chips while nothing is — and a fold button with a badge counting the filters on;
  - the **fold-under**, in place under the row: one line per group (the states with counts first, Sort by last), All / Less, a help line and Clear; it stays open until folded, and its state and size are kept per screen;
  - chips are **dragged** to reorder them within their group, whole groups by their heading, and into the row to pin them; a hold that does not move opens the chip's help; the drag start gives one short buzz (+118).
- **Where it is**: Apps (Allowed / Blocked / Bypassed / Excluded / Isolated; Show only — has a note, Wi-Fi blocked, mobile data blocked, roaming off, hidden / frozen; Kind; Groups; Categories; Sort by; 族) · DNS log (Allowed / Maybe blocked / Blocked, Other record types) · network log (Allowed / Blocked, then its rules) · Rethink log · each app's domain and IP logs (time window) · custom domain and IP rules · Events (severity as the share bar, source) · Snoop (state, severity, sort) · console log (level) · a WireGuard profile's apps (on this profile / not on it, 族) · the advanced blocklist view (selected, groups) · the block-free DNS list (protocol) · the profile and app pickers.
- **Removed**: the apps view's pill bar with its filled “All” and the icon filter row under it — the filter head replaces both.
- **Colours and measures are settings**: a new section “Filters” on the 白い熊 考直 UI page with 18 colour roles and a slider for every frame, glow, bar and badge measure; Maintenance has “Reset filter order”.
- **The firewall help page** (+113, +114) opens on a long press of an app row's rule icons, repeats that icon row at its top, and puts each rule's icon on its heading, in the row's order. The row's Wi-Fi, mobile data and roaming toggles explain themselves on a long press, and so do the filter icons.
- **Bottom bar**: on Apps and Logs the pills drew their labels below their frames in +115 — the filter head made the screen hand out the window insets again, and the base theme let every pill take the status bar's height as padding; fixed in +116. The icons now fill the pill's height, icon and label are centred together, with a wider gap on Home, Apps and Logs (+117, +119), and the pills no longer jump sideways when a tab is changed (+120).
- Every new string has its Japanese.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+112 — 2026-12-14

### 白い熊 考直

**Coming back to the app returns to the screen you left — and the apps view comes back with its search and filters.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+108 to +112.

- **Returning to the screen left works again.** A start from the launcher always landed on the home screen: the app-lock gate comes up first on every such start, and its coming up threw the remembered screen away a few milliseconds before the home screen asked for it. Only the home screen itself forgets the remembered screen now.
- **The apps view keeps its state.** The search text, the top-level and firewall filters, the categories, the groups and the note / hidden / roaming filters are saved when the view is left and taken back when it returns — after a start from the launcher, and after switching to Logs or WireGuard on the bottom bar and back. The scroll position is not kept.
- **A long absence no longer resets the app to its home screen** when it is taken from the recents list (`alwaysRetainTaskState` on the home screen).
- **Diagnostics → Last screen** (off by default, `lastscreen.txt`): each screen that is remembered, each time it is forgotten because the home screen came up, and what a start from the launcher found and did. This trace found the fault above. Two new strings, each with its Japanese.
- **Intent `KOJIKI_CONN_EXPORT`** (+108): writes the connection log of one app and one window of time to `diag/conns_<package>_<stamp>.txt`. String extras `pkg`, `from_ms`, `to_ms` (epoch milliseconds), optional `limit` (default 50000) and `token`; behind the shared automation gate; no reply — the outcome is traced under VPN restarts.
- Build 0.5.8+111 came out of two build runs at once and is not released.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+107 — 2026-12-14

### 白い熊 考直

**One-tap rule icons on every row of the apps view, and the toolbar row under the pill bar is a filter row now.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+106 and +107.

- **Four icons above the WiFi / data / roaming toggles** of each row: Exclude, Bypass Universal, Bypass DNS & Firewall, Isolate — the glyphs the bulk toolbar and the toggle badges already use. The lit one is the row's current rule, the others are dim; nothing is filled. A tap sets that rule, a tap on the lit one returns the app to None. A long press on the first three opens the rule-help dialog, on Isolate its name.
- **Same behaviour as the app screen**: the rule is stored with the row's own toggles allowed; Exclude is refused in VPN lockdown and for a non-app row already excluded; a uid shared by several packages asks first, as the toggles do.
- **The icon row under the pill bar no longer applies anything** (+107). It used to apply a rule to *every app the list showed* — one stray tap rewrote the firewall. It only filters now, in the order a row shows its own icons: *No rule*, Exclude, Bypass Universal, Bypass DNS & Firewall, Isolate, blocked on Wi-Fi, blocked on mobile data, roaming off. Lit = on, dim = off, never filled; a tap turns the filter on, a tap on the lit one turns it off; a cross appears at the left while any is on; “Show only:” names the row. The rules and Wi-Fi / data are one family (one at a time, sharing the pill bar's filter), roaming combines with them. The bulk apply code is no longer reachable.
- **The info dialog is rewritten** in the fork's own bordered box (upstream's Material alert came out with cut corners) and describes the filters.
- Three filters only the icon row has: Bypass Universal and Bypass DNS & Firewall apart (the pill “Bypass” is both), “No rule”, and “roaming off” (also named on the list's filter line). Fourteen new strings, each with its Japanese.
- **`APP-RULES-shiroikuma.md`**: a knowledge base of the apps with an unusual rule and the reason — what each rule costs in privacy, the decision rule (Bypass Universal by default, Exclude only for a recorded reason), the special apps with their status, and how to check which apps are really outside the tunnel. Mahōjūtan stays Excluded (LAN only, no internet or DNS).
- The row's own uid is left without them, like its toggles. The row icons of +106 used only existing strings.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+105 — 2026-12-14

### 白い熊 考直

**The apps view's pill bar wraps onto several lines, folds to one, and carries coloured icons.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+103 to +105.

- **The quick-filter pills wrap** onto as many lines as they need instead of scrolling sideways (a new dependency, FlexboxLayoutManager).
- **A fold chevron** at the right of the bar shows only the first line of pills or all of them; the choice is remembered. A long-tap on the chevron opens the manager. (+103 folded with the layout manager's own line limit, which piled the lines into one row — clipped pills, gaps, slivers; since +105 the bar is clipped to the height of its first line.)
- **Every pill has an icon** — all, allowed, blocked, Wi-Fi blocked, mobile data blocked, bypass, exclude, isolate, installed, system, non-app, has a note, hidden / frozen, groups, categories — **coloured by what the filter is about** (allowed green, every kind of block rose, bypass orange, kinds of app light blue, exclude, frozen and categories heavy blue, the rest the accent). The icon stays when the pill is on and takes the label colour on the yellow fill.
- **The long-tap menu of a pill is the black-yellow pill menu** with coloured icons — Clear this filter (green), Hide this pill (rose), Show or hide pills › (accent) — instead of a plain dialog.
- **Hold-and-move reordering works again**: the hold kept the list from taking over the drag; it is released once the drag starts. Dragging also works up and down now that the pills wrap.
- **Hidden pills can be brought back** from “Show or hide pills ›” in any pill's menu, or by a long-tap on the fold chevron.
- Three new strings, each with its Japanese.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+102 — 2026-12-13

### 白い熊 考直

**After a change of country — read from the network, not the time zone — Global WireGuard moves to the nearest profile.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+101 and +102.

- **A new country, no location held**: the app moves to the profile now nearest by itself, once the screen is off and the phone has been quiet for a minute, after testing that the profile responds — and says so in a notification that names the one it left. A change of place is not a ranking by speed; speed still switches nothing.
- **Where the phone is comes from the network.** The phone carries no SIM, so its time zone does not move by itself after a flight. While Global WireGuard is enabled the app asks IVPN's geo lookup, after a network change and at most every ten minutes, where the network's own address is — on its own connection, outside the tunnel — and takes the country, city and coordinates from the answer. “Nearest” is then measured from that point. A country chosen by hand still comes first; the time zone is the fallback when the lookup fails.
- The move and its notification now follow a change of the nearest profile, not of the country's name, so a move inside a large country counts too.
- **A held location is never left**, here either: the notification says that it stays.
- **The notification about the new country has two buttons**: “Use <nearest>”, which moves at once, and “Compare nearby”, which runs the speed check's nearby comparison and then reports the fastest profile beside the one in use, with “Use” for it.
- **“use ›” on the Speed card no longer holds the profile**: it is used from now on, failover stays free to move on from it, and a held location is released.
- A profile that the failure watch turned on for a failover or a return is turned off again when it is left; until now it stayed on.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+100 — 2026-12-13

### 白い熊 考直

**Global WireGuard: every tunnelled app leaves through one WireGuard profile, failing closed — with a failure watch, a speed check, a new bottom bar and an About page of the fork's own.**

Built on upstream `v0.5.8`. No engine change. Builds 0.5.8+092 to +100.

**Global WireGuard**

- **One switch on the home screen** sends every app in the tunnel through one WireGuard profile. Until now only the DNS questions were hidden from the network's operator; the host name and address of every connection stayed readable.
- **Nothing falls back to direct.** When the profile is off or gone, connections and lookups are blocked. “Go direct” is one tap on the card, lasts until “Back to WireGuard”, and survives a restart.
- **Which profile**: the nearest one by the phone's time zone, or one you hold with “Hold a location ›” (search, nearest first or by the tree's groups).
- **Apps with a profile of their own keep it**: an app bound to a Lockdown profile uses that alone; an app bound to another profile uses its own first and the global one when that does not respond. “Apps with separate WG ›” on the card lists them, releases one, or adds one (pick the apps, then the profile).
- **DNS rides the same profile**: the resolver's connection goes through it, and while blocked every lookup is refused. The DNS watchdog takes no resolver failover while global is on, and idles while blocked.
- The global profile is never turned off by the on-demand timer, and a profile that global turned on is not turned off while an app is bound to it.
- **Failure watch.** When data goes out and nothing comes back, when the engine reports no route, and every five minutes in any case, a test connection is made through the profile and the same one directly. Only “the profile fails while direct works”, twice at least 15 seconds apart, counts as a dead profile; when both fail the line is bad and nothing is switched. The watch pauses without a network, for 20 seconds after a network change, and after the phone slept.
- **Failover.** The five nearest other profiles are tried in turn; the first that responds takes over, open connections are closed, and a notification names both. A dead profile is passed over for 30 minutes, longer each time, up to 6 hours. **A held location is never left**: if it dies, everything is blocked at once.
- **When no profile works** everything is blocked, the card says so, and a notification offers **Go direct** and **Retry**; the app retries by itself after 1, 2 and 5 minutes, then every 15, and at once on a network change.
- **Back to the first choice**: the profile a failover left is taken back later, only with the screen off and the phone quiet. **Speed never switches anything.**
- When the time zone moves to another country, a notification names the profile now nearest; nothing is switched.
- **Automation**: intent `SET_WG_GLOBAL` (`state` on / off / toggle / direct / back, `hold` id / name / none, the shared token gate; result `OK:<state>:<profile>`); `KOJIKI_STATUS` carries `global_state`, `global_profile`, `global_hold`, `global_since_ms`, `global_reason`, `global_dead`; broadcast `KOJIKI_GLOBAL_BLOCKED` (`reason`, `at_ms`).
- Export and import carry the switch, the hold and the profile in use. Diagnostics → VPN restarts records `global wg: …`, `global wg watch: …` and `speed check: …`.
- Not yet seen in the field: a real profile failure, so the failover, the block notification and the return are unproven.

**Speed check**

- **A Speed card** under the WireGuard card. “Measure” downloads small samples over the line itself and over the profile in turn, three rounds, and shows per side the median rate, lowest–highest, the time to connect, a bar as long as the rate, and the profile's rate as a percentage of direct. By hand only; at most 14 MB (7 MB on a metered network).
- When the direct samples differ more than twofold the card says the line is unstable and compares nothing.
- “Nearby profiles ›” also measures the three nearest other profiles (at most 30 MB, said first); each has “use ›”, which holds it. Profiles that are off are turned on for the run and off again.

**Home screen, bottom bar, About**

- **Bottom bar: Home · Apps · Logs · WireGuard · Configure** — low outlined pills with a colour icon at the left of the label, thick-framed for the tab that shows. RPN is gone from it. The bar stays on the Apps, Logs and WireGuard screens, and a tap changes the view at once, with no slide.
- **Statistics and About** are the last two rows of Configure. The Configure tab is remembered across a launch from the launcher, as Apps, Logs and WireGuard already were.
- **About** no longer describes or links to Rethink: the paragraphs about it, sponsorship, Telegram, the bug report by email, Translate, the Web and Connect sections and the funders' logos are gone. Kept: the app's name and repository link, Authors, the licence, the version, the app's own tools. New: a link to the changelog.
- **Home cards** each carry a colour icon; the Global WireGuard card's shield and state dot are green while protected and red while blocked or direct; the pills of the two new cards have colour icons.
- **A long tap explains**: every pill of the two new cards, the Global WireGuard switch and every card of the home screen opens a dialog saying what it does.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+091 — 2026-12-08

### 白い熊 考直
- **The version code is a plain number now.** `gradle.properties` carries `FORK_VERSION_CODE`, raised by one with every build and set as the installed code as it is; it is no longer computed as `3 × 10000000 + VERSION_CODE × 10000 + BUILD_NUMBER`. It continues from 0.5.8+090's `30700090` with `30700091`, so the update installs as an upgrade.
- The build counter starts again at `+000` on the next upstream tag (it was `+001`). The unused `UPSTREAM_AHEAD` key and its `-N` name suffix are gone.
- This changelog moved from `CHANGELOG.md` to `CHANGELOG-shiroikuma.md`, each release with its date and upstream's notes for the base it newly brought.
- The repository's own build and sync instructions were retired in favour of shared ones; the conflict loop used when replaying the fork onto a new upstream tag is kept as `tools/rebase-loop.sh`.
- No change in the app's behaviour, and no engine change.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+090 — 2026-12-07

### 白い熊 考直

**The WireGuard page is a tree of groups with a switch each, ninety profiles start in under a second, a profile is turned on when an app asks for it, and Compare finds the fastest one — nearest first, with the profiles off.**

Built on upstream `v0.5.8`. Covers builds +065 to +090. No engine change.

#### The WireGuard page is a tree of groups
- Profiles are arranged in groups and subgroups, as deep as wanted. A group row is a framed box: fold arrow, name, “12 of 30 on”, a switch, a “⋮” menu, and a six-dot handle at the right.
- **One tap on a group's switch turns every profile below it on** — or off, when all are on. The switch has three states (off · some · all). Turning off profiles that are on with Lockdown asks first.
- Groups are folded by default; the fold state, the order and the names are kept across starts.
- **Drag by the handle** to reorder or move between levels: the dropped row takes the level of the row above it — into an unfolded group as its first child, after a folded group or a profile as its neighbour. A group folds when its drag starts.
- Group menu: Select its profiles · New subgroup · Rename · Move to a group… · Delete the group (its content moves one level up). “New group” is the last row of the page.
- A newly imported profile lands at the end of the top level.
- **Carried in Export / Import** (the WireGuard category): the whole tree, mapped to the new profile ids. An older build skips the entry.
- **Arranged once** on the first opening: “Finaltek” with the hub profile renamed “SSH hub” (the old name still resolves in `SET_WG_STATE`, `SET_WG_APP` and `KOJIKI_WG_PROXY`), and “IVPN” › continent › country › city, read from IVPN's server names — 欧州 › CZ チェコ · Praha › `cz-pra-cz1`. After that nothing is filed automatically.
- The page no longer puts the profiles that are on first: its order is the tree's.

#### Ninety profiles start in under a second
- The engine's `GetProxy` sleeps 2 s for a WireGuard id it does not hold, and upstream asked “is it there?” with it before every add and in every status read. Measured on +080: one profile every 2.0 s, 90 profiles up after 183 s — and again after every DNS-watchdog recycle or network loss.
- The fork now asks `HasProxy` first. **Measured on +081: 90 profiles in the engine 0.6 s after it came up, 89 local proxies listening within 27.5 s, none failed.**
- A profile that is being added is not added a second time (the start, a network change and the proxy handler each added what they found missing — one profile three times).
- Trace lines under Diagnostics → VPN restarts: `wireguard add <name> (<id>): engine N ms …`, `wireguard start: N profile(s) added in N s`.
- For scale: 90 profiles on weigh about 130 MB of memory and 47 threads more than 90 profiles off.

#### Profiles on demand
- `KOJIKI_WG_PROXY` takes the string extra **`wake=1`**. When the asking app may use that profile's local proxy and the profile is off, kojiki turns it on, waits (at most 5 s) until the proxy listens, and answers as usual.
- The answer's new extra `wake`: `woken` · `renewed` · `on` (it was on anyway) · `failed: <why>`. Every one of them is sent only once the proxy listens.
- A profile kojiki woke is **turned off again after 10 minutes** with no new ask and under 4 KiB a minute through it. A profile that was on before, or switched by hand meanwhile, is never turned off by this. The woken set survives a restart of the process.
- Traced as `wireguard on demand: …`. 白い熊 火狐 sends `wake=1` from 161.0.1+017.
- `KOJIKI_WG_PROFILES` adds two fields per profile: `path` (the names of the groups it stands in, outermost first) and `place` (its position when the tree is read from the top) — for a picker that shows the same tree.
- Not in this build: a mark on the card of a woken profile, a setting for the 10 minutes, waking by an app bound to the profile directly.

#### The order of an app's profiles, and Compare
- An app bound to several profiles uses the first one that is on and reaches the destination. “Order · Compare ›” on the app's row opens the list; a tap on a profile makes it the first choice.
- **Compare** measures each ticked profile once through its local proxy: the time to a TLS connection, then a download of at most 3 MB or 6 s. **A profile that is off is turned on for its test and off again**; one that was on is not touched.
- Two starts: in the list's order, or **nearest first** — by distance from here to the server's city, read from the profile's name. “Here” is the country of the phone's time zone, or one chosen by hand (“From: … ›”); no location permission, nothing asked of the network.
- The list sorts itself by download rate as results come in and shows the distance in km. Each row has the profile's own switch: **turning the winner on is done by hand**; “Save” stores the order only.
- While a comparison runs there is one button, “Stop comparing — 3 of 89 measured”, which leaves the dialog open with what was measured. The run goes on when the dialog or the app is left.
- The bottom button is “Close” while the order is unchanged, and “Cancel” / “Save” once it was changed. “All” / “None” / “The ones that are on” show which one is in effect by a thick frame.
- The connect time of a profile turned on for its test includes its first handshake — read the rate.

#### Many profiles at once
- **Selection on the WireGuard page**: long-tap a card to start, taps add, the “Select ›” pill opens the menu — all / none / the ones that are on · turn on / off · add apps (switch off or on) · switch apps off · remove apps · local proxy on / off · allow apps · move to a group · delete.
- **A local proxy has its own list of apps that may use it**, apart from the profile's list of bound apps; `KOJIKI_WG_PROXY` and `KOJIKI_WG_PROFILES` answer by that list. Exported with the profile.
- A name that several profiles share (a provider's list imported twice) is resolved to the one the asking app may use, then to one that is on.
- The home screen's Proxy card counts a profile the engine does not hold yet as idle, not as failing.

#### Japanese
- Every string of the above has its Japanese translation.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+064 — 2026-12-06

### 白い熊 考直

**An app can ask which WireGuard profiles it may use — so the browser's “WireGuard profile” setting becomes a picker instead of a typed name.**

Built on upstream `v0.5.8`. No engine change.

#### Query `KOJIKI_WG_PROFILES`
- Action `com.celzero.bravedns.intent.action.KOJIKI_WG_PROFILES`, receiver `com.celzero.bravedns.receiver.KojikiGuardReceiver`. Extras `reply_package`, `reply_action`, `request_id`, `token` (only while “require token” is on) — the same reply form and the same automation gate as `KOJIKI_WG_PROXY`.
- The answer, to `reply_package` only: `op=wg_profiles`, `ok`, `error`, `version`, `count` and `profiles` — a JSON array, ordered by id, of `{"id","name","on","lockdown","proxy","port"}`; `proxy` is the local proxy's state (`off` / `up` / `profile_off` / `no_vpn` / `failed`).
- **Only the profiles on whose app list the asking app stands are named** — the rule that already guards the proxy's credentials. An app on no list gets `count=0`, so a stranger learns no profile name, and every entry a picker offers is one the app can really use.
- Never a password; the app asks `KOJIKI_WG_PROXY` for the profile it chose. A profile can be renamed, its id stays — store the id.
- Catch-all profiles, and every profile in Simple mode, have no app list and are left out.
- Traced under Diagnostics → VPN restarts: `guard wg_profiles: asked by '<pkg>' → N profile(s)`.
- Measured on the phone with 白い熊 火狐 161.0+010: one request, answered with its one profile.

#### Measured with this build: WireGuard tabs leak nothing beside the tunnel
- Read from kojiki's engine trace, in the last three of seven test loads: the page's host is resolved only by the profile's DNS, and the browser's own uid makes no lookup of it and opens no connection to it. The leaks found on the way (an early connection, two connectivity checkers) were the browser's and were closed there.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+063 — 2026-12-06

### 白い熊 考直

**The apps of a WireGuard profile sit in its card with a switch each, a profile can open a local proxy for single connections, and a page opened in a browser that has just come to the front is no longer answered “address not found”.**

Built on upstream `v0.5.8`. Covers builds +060 to +063. **Engine change**: one more patch (the proxy server's password check), on top of the eight before.

#### The apps of a WireGuard profile, inside its card
- On the WireGuard page (Advanced), every profile card lists its apps: icon, name, a line that says what really happens to the app's traffic, and a switch that puts the app on the profile or takes it off in one tap.
- **A switched-off app stays on the list.** Upstream forgets an app the moment it is taken off a profile; the fork keeps a list per profile, so the row is still there to switch back on.
- **A switch holds from the next request.** It closes the app's open connections; upstream changed the route for new connections only, so a browser moved onto a profile kept talking over its old route. The trace says what the engine answered (closed them · had none · no tunnel).
- The line under the name: “through this profile” · “only 10.9.0.0/24” (a binding limited to destinations) · “also on <other profile>” · “the profile is off — goes out directly” · “the profile is off — blocked” (Lockdown) · “outside the tunnel (Exclude)” · “kept off every proxy”. For the last two the switch is disabled.
- **“Add ›” is a picker of its own**: search by name, package id or uid, tap to pick, “Add”. The picked apps arrive with their switches off, so nothing changes for an app until its switch is turned on. Upstream's full list, where a tick binds at once, stays on the profile's detail screen.
- **A switch that would block the app asks first.** Turning an app on while the profile is off and has Lockdown would leave it without any network; the question offers “Turn the profile on”, “Bind anyway” and “Cancel”.
- The header “Apps · 1 of 3 on” folds, per profile. A tap or long-press on a row opens a menu: Destinations… · The app's rules · Remove from this list. More than eight rows end in “and N more ›”.
- No list for a catch-all profile or in Simple mode, where every app goes through the profile anyway.
- The list of a profile travels in Export / Import and is dropped with the profile.

#### Automation: `SET_WG_APP`
- Action `com.celzero.bravedns.intent.action.SET_WG_APP`, receiver `com.celzero.bravedns.receiver.SetWgAppReceiver`. String extras: `wg` (profile id or name), `pkg`, `state` (`on` / `off` / `toggle`), `token` (only while “require token” is on).
- It takes the same path as the switch — every package of the uid, the list, the closed connections — and answers `OK:on`, `OK:off` or `ERROR:…` as result data.

#### The local proxy of a WireGuard profile
- Routing in a VPN app is by app: an app is on a profile whole, or not at all. For *some* connections of an app to use a profile — some tabs of a browser — the app has to choose them itself and needs a door to send them to. Each profile can now open one: an **HTTP proxy (CONNECT) on `127.0.0.1`**, port 18470 + the profile's id, with a user name and a random password.
- **What goes into it leaves through that profile and nowhere else.** Measured: 195.181.160.173 through the proxy against 182.253.163.249 directly.
- **Names are resolved inside the tunnel**, by the profile's own DNS — a proxied connection leaks no lookup.
- **Fail closed, twice.** With the profile off, the VPN off or the row's switch off, nothing listens on the port and a connection is refused. And every connection the server takes is checked again before it is dialled.
- The row “Local proxy · 127.0.0.1:18473” is the last one of the profile's app list, with a switch and a state line. Its menu: **Test** (asks an address-check host through the proxy and directly and shows both addresses, or says in plain words what went wrong), Copy the address, New password.
- **Query `KOJIKI_WG_PROXY`** (receiver `KojikiGuardReceiver`, extra `wg`, the usual `reply_package` / `reply_action` / `request_id`): answers with the profile's state and — only to a package that is on that profile's list — host, port, user and password. Anyone else gets `not-on-list`.
- Export carries the switch and the port, never the password.
- Why HTTP and not SOCKS5: the engine's SOCKS5 server accepts only a plain TCP connection as its exit, which a connection through WireGuard is not.

#### Engine
- *rnet/http: take the proxy's credentials from Proxy-Authorization; end the 407 instead of a nil call.* The engine's proxy server looked for its password in the header meant for the web site, so every ordinary client was refused; and its refusal of a CONNECT with a wrong password called a function that was not there, which would have taken the engine down.

#### “App not in use” no longer refuses an app that has just come to the front
- A browser opened on a link showed “address not found” for almost every page, and loaded it on reload. The trace showed the lookup answered correctly — from the cache, in under a millisecond — and turned into `0.0.0.0` by the firewall one millisecond later: the app was in front, but its “in use” mark is set from a report that arrives a moment after.
- Before that rule refuses, Kōjiki now asks the system which app's window is in front. The app in front is marked and let through; otherwise it looks once more a quarter of a second later, at most once per app in five seconds. A locked screen keeps the rule as it was.
- Diagnostics → Apps in use records each such case, and each lookup the rule did refuse.

#### Translation
- Every new string is in English and in Japanese.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+059 — 2026-12-05

### 白い熊 考直

**Hotel Wi-Fi no longer leaves the phone without DNS, an app opened by an unfreeze shortcut is no longer refused as “not in use”, and the traces follow the phone’s time zone.**

Built on upstream `v0.5.8`. Covers builds +057 to +059. No engine change.

#### A network Android has not validated is used
- Upstream’s setting “stall when there is no network” is off by default, which should let the VPN use a connected network that Android has not validated yet. The flag was negated twice on its way, so the opposite happened: a Wi-Fi with internet and a default route was refused for as long as Android’s check did not pass.
- On a hotel network whose own DNS let that check time out, this left every lookup failing for 85 minutes, until the VPN was restarted by hand. Such a network is now used at once.

#### The DNS watchdog idles without a network
- Seventeen of twenty-four engine recycles over two days of travel came while the phone had no network at all, where neither a recycle nor another resolver can help. The watchdog now takes no action — no recycle, no failover, no stall alarm — until a network is back.
- When one returns, failures left over from the gap are dropped and the warm-up starts afresh. Three further recycles had come within two minutes of a return, on such leftovers.

#### “App not in use”
- Kōjiki forgot every “in use” mark whenever the home screen reported a change, also while another app was in front. Unfreezing, installing or updating an app changes the home screen’s icons — so an app opened by an unfreeze-then-run shortcut lost its mark while opening, and a static first screen never set it again. Its lookups were answered `0.0.0.0` for as long as it stayed on screen.
- The marks are now wiped only when the home screen is the window in front. A change it reports from behind another app is ignored, that app gets its mark, and one more look 1.5 s later keeps a mark from outliving the app’s time in front.

#### Diagnostics
- New switch **Apps in use** (off by default, trace `inuse.txt`): each mark, each wipe and each ignored report from the home screen. English and Japanese.
- **Trace stamps follow the phone’s zone and carry the offset** — `2026-12-05 22:52:35.035 +08:00`. The stamps had kept the zone the app was started in, seven hours off after a flight. The “Stored” line and the purge list read each line by its own offset.
- Under **VPN restarts**: every renewal of the VPN interface is written with its cause.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+056 — 2026-11-29

### 白い熊 考直

**The base rules of a new phone cover Huawei phones, the phone uid, the media server and the apps that hold a connection in the background.**

Built on upstream `v0.5.8`. Covers build +056. No engine change.

#### Base rules for a new phone
The list was checked against the export of a Huawei phone (334 rows), on top of the Samsung export it was first agreed from.

- **Huawei’s counterparts of the Google parts**, with Bypass Universal: HMS Core (`com.huawei.hwid`) — push for every app, account sign-in, location; Huawei Services Framework (`com.huawei.android.hsf`) — registers the phone for push; Huawei location services (`com.huawei.lbs`) — network location and satellite assistance data; Huawei Cloud (`com.huawei.hicloud`) — cloud sync and Find Device. On a phone without them the rows read “not on this phone”.
- **The phone uid** (`com.android.phone`, all of uid 1001), with Bypass Universal: picture messages, Wi-Fi calling and the carrier’s settings. It had been left out of the list; it is never “in use”, so a plain allow is cut on a locked phone.
- **The media server** (`no_package_1013`), with Bypass Universal: it plays the streams that apps hand to the system player, also while the screen is locked.
- **The network-stack entry finds two more names**, `com.google.android.networkstack.permissionconfig` and `com.android.networkstack.permissionconfig`. On a Huawei the stack itself runs inside uid 1000 and only that package carries uid 1073, so the entry read “not on this phone” there.
- **Android Auto** (`com.google.android.projection.gearhead`), with Exclude: wireless Android Auto runs over the car’s own Wi-Fi, which has no internet, and reaches the car only outside the tunnel.
- **Apps that hold a connection in the background**: 白い熊 輪電話 (`shiroikuma.rindenwa`), 白い熊 ArcaneChat (`shiroikuma.arcanechat`) and KDE Connect (`org.kde.kdeconnect_tp`) with Exclude; 白い熊 SimpleX (`shiroikuma.simplex`) and 白い熊 FairEmail (`shiroikuma.fairemail`) with Bypass Universal.
- Android Auto and the five apps are saved by package name where they are not installed yet, and their rule lands on install.
- Each new entry has its reason line in English and in Japanese.
- As before, nothing is set until the shield glyph in the apps view is tapped and “Apply” is chosen.

#### Note for a phone that already has rules
- “Apply” keeps an Exclude, Isolate or Bypass DNS & Firewall set by hand on a Bypass Universal entry — so the four Huawei parts above stay excluded where they are excluded already.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+055 — 2026-11-29

### 白い熊 考直

**Termux, 白い熊 自由作業盤 and 白い熊 Jami join the base rules of a new phone.**

Built on upstream `v0.5.8`. Covers build +055. No engine change.

#### Base rules for a new phone
- Termux (`com.termux`) and 白い熊 自由作業盤 (`shiroikuma.jiyusagyoban`) are in the list, with Bypass Universal. An app that holds a connection in the background — an ssh tunnel, a scheduled task — is never “in use”, and on a locked phone it is cut by “Block all apps when device is locked” as well. After an update to 0.5.8+054 the ssh tunnel of a phone that is reached only through it stayed cut for three hours.
- 白い熊 Jami (`shiroikuma.jami`) is in the list, with **Exclude**: its calls and messages arrive peer to peer and reach the phone outside the tunnel.
- Exclude is a third kind of rule in the dialog, beside Bypass Universal and Allow. The Exclude entry replaces a Bypass Universal or a plain rule on that app; an Isolate or a Bypass DNS & Firewall set by hand is kept.
- Where one of the three is not installed yet, its rule is saved by package name and lands when the app is installed.
- Each entry has its reason line in English and in Japanese; the “Exclude” label reads 除外.
- As before, nothing is set until the shield glyph in the apps view is tapped and “Apply” is chosen.

#### Note for an install updated from 0.5.8+049 or older
- Since 0.5.8+050 five Universal rules are on by default: device locked, unknown source app, bypassed DNS, newly installed apps and port 80. A switch that was never touched has no stored value, so on an updated install these rules go on with the update. Apply the base rules, or give Bypass Universal to the apps that must keep a connection in the background, before relying on such a phone.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+054 — 2026-11-29

### 白い熊 考直

**白い熊 応用管理 joins the base rules of a new phone.**

Built on upstream `v0.5.8`. Covers builds +053 and +054. No engine change.

#### Base rules for a new phone
- 白い熊 応用管理 (`shiroikuma.oyokanri`) is in the list, with Bypass Universal. Before it installs an APK it looks the file up at VirusTotal, and “Block any app not in use” refused that lookup even while the app was on screen — the scan ended in “Unable to resolve host”.
- Where the app is not installed yet, the rule is saved by package name and lands when it is installed, like the other entries of that kind.
- The entry has its reason line in English and in Japanese.

#### Builds
- +053 carried the same entry with Exclude instead of Bypass Universal; it was not released.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+052 — 2026-11-29

### 白い熊 考直

**An app can use a WireGuard profile for chosen destinations only; a new phone gets its base rules in one tap; the UI page opens with App language.**

Built on upstream `v0.5.8`. Covers builds +050 to +052. No engine change.

#### Per-app destinations of a WireGuard binding
- A binding of an app to a profile can carry a list of address prefixes, one per line, for example `10.9.0.0/24`. An empty list means the whole profile, as before.
- With a list, only the app's connections to those destinations use the profile. Every other connection of the app, and its DNS lookups, leave as if the app were not bound: also while WireGuard is down, and whatever the profile's Lockdown says.
- A connection to a listed destination while the profile is down is refused, as Lockdown demands.
- It is set on the profile's apps list: a bound app shows a pill under its name, “all destinations ›” or “only 10.9.0.0/24 ›”, which opens the editor. Text that is not an address or a prefix is refused and nothing is stored.
- Why: one profile with one key can be a full tunnel for one app and a line to a single network for another. A second profile with the same key cannot do that; the two would fight for the one session the other end keeps per key.
- The lists are stored by package name, travel in the WireGuard category of the export, and go when the profile is deleted.
- The apps list of a profile now searches the package id and the uid, not only the label.

#### What a fresh install blocks
- Five Universal rules are on by default: block when the device is locked, when the source app is unknown, when DNS is bypassed, newly installed apps, and port 80. A choice already stored is not touched.
- “Block any app not in use” is wanted by default too, but it works only with the app's accessibility service, and upstream switched the setting off whenever that was missing. The fork now keeps the intent apart from the setting: while the rule is wanted and the service is not granted, opening the app shows a dialog that explains it, opens the accessibility settings or the app's info page (for Android's “restricted settings” on an app installed from a file), or turns the rule off for good. Once the service is granted, the rule switches itself on.

#### Base rules for a new phone
- A shield glyph in the apps view's header opens a list of the few parts a phone needs once everything is blocked, each with its rule, its state on this phone and the reason; “Apply” sets them.
- Bypass Universal: Google Play services, Google Services Framework, the network stack, the download manager, Play Store, remote key provisioning, GPS, the captive-portal login, the Android system (all of uid 1000) and Intune Company Portal. Allow: PingID and 白い熊 火狐.
- An entry that is not installed yet is saved by package name and gets its rule when it is installed. An Exclude, Isolate or Bypass DNS & Firewall set by hand is kept. Nothing outside the list is changed.

#### 白い熊 考直 UI page
- “App language” is the first section and the first chip. Its picker shows 日本語 and English as two pills on top and, in a box that scrolls by itself, “System default” and the other listed languages, each with its flag, its country and its tag. The row in Settings opens the same picker, and the choice is put back at every start.
- The list of languages is short: Japanese, English, and the languages with four fifths or more of the app's strings — Chinese (simplified), Czech, French, German, Hungarian, Indonesian, Korean, Lao, Romanian, Spanish, Turkish. The other translations stay in the package.
- Every section heading and every chip of the index carries the section's icon, in one of seven colours by what the section is; the seven are settable roles.
- The defaults of four menu icon colours moved off violet and magenta: heavy green, heavy blue, light blue and rose.

#### Fixes
- On a Samsung with Android 16 every view the fork draws with a frame lost its side padding: pills came out as circles with the label under the frame, chips had no room, and the row icons of the UI page were invisible. The fork's own views now set their padding after the background, as start and end.
- The Export / Import dialog's Cancel, Import and Export are flat pills; Export is the main one.
- The four glyphs in the apps view's header have a size of their own, 28 dp. They used to be as tall as the row, which a taller search field blew up to about 45 dp.
- The Universal screen drew every row's icon twice.

#### Engine
- firestack `d3d530ea3e` plus the fork's patches, branch `kojiki-doh-idle-058` at `3c293b0a` — unchanged.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+049 — 2026-11-25

### 白い熊 考直

**A WireGuard tunnel answers at once after the phone has dozed, instead of after 15–26 seconds.**

Built on upstream `v0.5.8`; one engine change, no change in the app's own code.

#### WireGuard after a doze
- While a phone dozes its CPU is suspended, and the engine's clock (`CLOCK_MONOTONIC`) stood still with it. After the sleep the engine therefore took its WireGuard session for a fresh one, while the other end — on real time — had discarded that session after 180 s. The first packets were encrypted with a key nobody held any more and were dropped unseen.
- A new handshake went out only when WireGuard's “sent data, heard nothing” timer ran out: 10 s + 5 s. Measured on two phones, the first connection through the tunnel after a doze took 15–26 s; a local connect succeeded at once, then nothing came back.
- The engine is now built with a second Go-runtime overlay patch (`tools/runtime_boottime_linux.patch`): the runtime reads `CLOCK_BOOTTIME`, which counts the time spent suspended, on all four ABIs — the patch the official WireGuard Android app carries. The engine sees the key's real age and shakes hands before the first packet.
- Not changed: a dozing phone still sends no keepalives. That would need a wake lock, at a cost in battery, and a connection the phone starts itself does not need it.
- The clock applies to the whole engine, not only to WireGuard: every interval it measures now includes the time the phone slept.

#### Engine
- firestack `d3d530ea3e` plus the fork's patches, branch `kojiki-doh-idle-058` at `3c293b0a`.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+048 — 2026-11-25

### 白い熊 考直

**The VPN survives a short network loss and comes back by itself after a reboot; the whole app speaks Japanese, in one wording; Split DNS is off by default.**

Covers builds +039 to +048.

#### A short network loss keeps the VPN interface
- Upstream restarts the VPN on every change between “a network” and “no network” — on the loss and again on the return — and Android then aborts every connection other apps hold. An access point that moved the phone between its radios four times in three minutes cost every connection four times.
- A loss is now held for 15 s before the VPN is told. A network that is back in time is an ordinary network change and restarts nothing, unless its MTU or routes differ.
- The retry after “no usable network” no longer sleeps 10–30 s on the one worker that handles network events. That sleep delivered “no network” late and made “the network is back” wait behind it.
- Diagnostics → VPN restarts records the held loss, the return, and — when no network is usable — what each candidate network lacked: internet, validation, a captive portal, default routes.

#### The VPN comes back on every process start
- After a reboot the VPN could stay down until the app was opened, and no line anywhere said which link of the boot chain had failed.
- On every process start the app now checks at +2, 10, 30, 60, 120 and 300 s whether the VPN is wanted and missing, and starts it — under upstream's own conditions: not when it was stopped by hand, not with always-on set, not without VPN consent, and near boot only with “Auto-start on power-up” on.
- Diagnostics → VPN restarts records the process start, the boot broadcast, every outcome of the boot worker, each start attempt with a refusal's reason, the service being created, and WireGuard's state 30 s and 90 s after the VPN is up.

#### Split DNS is off by default
- Upstream turns “Split DNS (experimental)” on from Android 11. A bound app's lookups then go to the WireGuard profile's DNS through the tunnel, and a profile that carries only the VPN network delivers nothing there: on two fresh installs every name failed at once while literal addresses worked. A choice already stored is not touched.

#### A removed resolver leaves the WireGuard profile
- A profile whose DNS line names 10.9.0.1 — a resolver that no longer exists — is rewritten to 9.9.9.9 once, on the first load of the profiles, before the engine sees them; only if the result parses, and written beside the file and moved over it. Recorded under Diagnostics → VPN restarts.

#### Japanese
- **Every string the fork adds** has its Japanese: the 白い熊 考直 UI page, Diagnostics, Export / Import, automation, notes, groups, quick filters, sort, shared uids, roaming, the STOP dialog, the stopped-VPN notification.
- Moved out of the code into translated strings: the names of the 144 colour roles and their 16 areas, the firewall-rule help dialog, and the DNS watchdog's notifications.
- **The 739 upstream strings that upstream's Japanese translation lacked** are translated too — more than half of the app, the three firewall buttons among them.
- **One wording, kanji before katakana**: 規則, 遮断, 遮断一覧, 記録, 端末, 書き出し / 読み込み, 中継, 版, 取り消し, 利用者, 既定, 独自; 全体, 回避, 除外, 隔離, 信頼. Upstream's older Japanese strings were brought to the same terms.
- Four old English strings said “folder”; they say “directory”.

#### Built on
Upstream `v0.5.8`; engine unchanged from 0.5.8+036.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+038 — 2026-11-22

### 白い熊 考直

**Switches at their real size, and row icons that follow the font.**

#### Switches
- Every switch in the app was drawn at about 30 × 13 dp instead of 52 × 28 dp, with the dot as tall as the outline — since the outlined switch arrived in +026. The dot was centred with an inset, and Android's switch widget takes such an inset for an optical margin of the thumb and shrinks the track by it on all four sides. The dot is now placed in a way the widget leaves alone, so the outline has its full size and the dot sits inside it with the same gap all round.

#### Row icons on the 白い熊 考直 UI page
- A row's icon is now sized by the row's label: 1.25 × the label's text size, never under 18 dp. It was a fixed 18 dp, which read as a footnote mark beside a large bold label.
- The size is read when the row is laid out, after the font settings have been applied, so it follows the font size that is set.
- The gutter grows with the icon — the icon's left edge stays put and the row's content moves right — and the icon is centred on the label's first line instead of on the whole row.
- The icon of a section heading follows the heading's text size by the same rule.

#### Built on
Upstream `v0.5.8`; engine unchanged from 0.5.8+036.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+036 — 2026-11-22

### 白い熊 考直

**Lookups that took seconds, and pages that took tens of seconds, on mobile data with IPv6 — three faults found and fixed. IPv4 only becomes the fork's IP version, and the engine can now be watched from Diagnostics.**

Covers builds +031 to +036.

#### Hosts without an IPv6 address stalled every page
- With the tunnel carrying IPv6, an app asks for a host's IPv4 and IPv6 address and Android waits for both answers. For a host that has **no** IPv6 address the engine does not pass on the empty answer: it makes one up (DNS64, meant for IPv6-only networks). That made-up answer went out in a fraction of a second but carried the wrong question section — the IPv4 question the engine had asked itself — so every resolver discarded it and waited out its full timeout. Measured: no usable answer in 10–25 s for the first lookup of `stackoverflow.com`, `amazon.com`, `x.com`, `twitter.com`, `duckduckgo.com`; several hosts of a `claude.ai` page are of this kind, which made that page take tens of seconds.
- **Engine patch:** the made-up answer carries the question that was asked. First lookups of such hosts now answer in 0.07–0.5 s.
- **No translation where none is needed:** on a network with native IPv4 the fork now tells the engine to translate nothing at all (upstream always used “auto”, even with its translation setting off), so the empty answer is returned at once. The mode is set again on every network event, not only on a restart.

#### Android's encrypted-DNS probes no longer cost seconds
- With private DNS on “automatic”, Android probes port 853 on the DNS addresses of the VPN. The app blocks those connections, but the engine held every repeatedly blocked connection open for 1–30 s before closing it, and Android fell back to plain DNS only when the connection died: every lookup took 1–6 s.
- **Engine patch:** a blocked connection to port 853 is refused at once. Lookups through the system resolver: 60–150 ms.

#### IPv6 connections of an app on a WireGuard tunnel
- An app bound to a WireGuard tunnel that carries no IPv6 had every IPv6 connection reset, on a network whose own IPv6 worked — so the existing IPv4 fallback, which armed only when the network had no IPv6 route, never fired.
- **Engine patch:** the host's IPv4 addresses now accompany every IPv6 connection made through the app's DNS, tried only after the IPv6 ones fail.

#### The temporary DNS failover returns again
- Since the v0.5.8 base the failover to Google never came back: the watchdog asked “am I on the fallback?” by comparing a stored name that upstream had changed to “name,url”, so the comparison was never true, the return concluded that the setting had been changed by hand, and dropped its plan. The phone stayed on Google until someone noticed.
- The test now reads the selected resolver itself. On its first start this build puts a phone stranded that way back on Quad9 Secure, once.
- Failure lines in the DNS trace keep the end of the engine's message, where the cause is.

#### IPv4 only
- IPv4 is the fork's IP version. Upstream's **Fixed** network policy switched the tunnel to “IPv4 & IPv6” silently and locked the IP-version row; it no longer touches the IP version, and the row stays usable under every policy.
- A stored “IPv4 & IPv6” or “Auto” is set back to IPv4 once, on the first start of this build. A choice made afterwards is kept.

#### Diagnostics: the engine
- **Engine log** — a new switch, off by default, with its own trace `engine.txt`: the engine's own lines about name resolution, address translation and the resolver's connections. While on, the engine runs at its verbose log level, which costs some speed.
- **Dump engine threads now** — writes the stack of every thread inside the engine.
- **Translation probe (2 min)** — forces translation to “auto”, captures the engine log and samples the engine threads in the translation path every 2 s; it ends by itself. It can also be started without the screen, by the intent `com.celzero.bravedns.intent.action.KOJIKI_DIAG_PROBE` to `KojikiGuardReceiver`, behind the same gate as the guard intents. This probe is what found the wrong question section.
- **VPN restarts** now also records what Android reports about private DNS on each network (active, server name, validated servers, DNS servers), and the blocked port-853 connections to the VPN's DNS addresses, summed per minute by app id and address.

#### Smaller
- Every flash message of the 白い熊 考直 UI page uses the themed black-and-yellow toast.

#### Built on
Upstream `v0.5.8`; engine `d3d530ea3e` plus seven fork patches (branch `kojiki-doh-idle-058` of the fork's firestack).

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+030 — 2026-11-21

### 白い熊 考直

**A third per-app toggle for roaming, a bypass that can be limited to one network, and a theme in which every colour of every item can be set.**

#### Roaming, per app
- Every row of the apps view has a third toggle, right of the mobile-data one: **Roaming**. The app screen has the same button, and the bulk toolbar a glyph that sets it for every listed app.
- Roaming off means the app has no network while the phone's data leaves over a roaming mobile network. It holds under **every** status: a bypassed app and an excluded app are refused too.
- An excluded app runs outside the tunnel, where nothing can be blocked. While data roams, an excluded app with roaming off is therefore taken back into the tunnel and blocked there; the VPN restarts by itself when roaming starts or ends.
- DNS lookups of a roaming-blocked app are refused as well.
- Roaming is read off the network the traffic actually leaves by, so WiFi abroad blocks nothing.
- Roaming is mobile data: when an app's mobile-data toggle is off, its Roaming toggle is drawn struck and dimmed, and a tap only says why. The app's own roaming choice is kept and returns when mobile data is allowed again.
- The setting is stored by package name and travels in the per-app firewall export.
- The bulk dialog has a test switch, “treat mobile data as roaming”, held in memory only, to try the rule without leaving the country.
- The log names the rule: “Rule #1R”, the app's Roaming toggle is off.

#### A bypass on one network only
- Tapping the WiFi or mobile-data toggle of a bypassed app used to end the bypass. It now blocks or allows only that network and keeps the bypass, so an app can be **bypassed on WiFi and blocked on mobile data**, or the reverse. Choose the bypass first, then tap the toggle.
- The blocked side is drawn struck; the other stays lit with the bypass badge. The status line names both parts.
- Exclude and Isolate are unchanged: a toggle still returns such an app to ordinary rules.
- The firewall help dialog describes the new behaviour.

#### DNS follows the per-network block
An app blocked on one network only still had its DNS lookups answered on that network; lookups were refused only when both networks were blocked. They are now refused on the blocked network too, with the same metered test the firewall uses.

#### Excluded apps read as allowed
An excluded app's WiFi and mobile-data toggles were greyed, as if off. Its data passes freely, so they are now lit, with the Exclude badge.

#### Every colour is a role
- The theme has **144 colour roles in 16 areas** — buttons, dialogs, switches and marks, menus, icons, chips and tags, bars and tabs, text, surfaces, status colours, firewall rule buttons, home screen, servers, tour and more. Each role has a swatch on the 白い熊 考直 UI page in the section of its area, a ↺ that returns it to its default, and travels in the Appearance export.
- The defaults are the two primaries, yellow `#FFFF00` and black `#000000`; a role that is not set follows them.
- The roles reach the whole app, not only the parts code repaints: they are laid over the app's colour resources at run time, so upstream's own layouts follow them without being edited. This needs Android 11; older Android shows the defaults.
- **Reset all colours** and **Reset section order** are in a new Maintenance section.

#### Pills, switches, menus
- Every button is an outlined pill: a 3 dp frame and bold text for the main action, 1.25 dp otherwise, red for an action that deletes. No filled buttons remain; icon-only buttons stay glyphs.
- Every switch is an outlined pill with a solid dot, with a colour role each for on and off.
- Popup menus are full-width pill rows with an icon coloured by what the row does, a › on rows that open something, red for rows that delete, and clear dividers between groups. A menu no longer scrolls while the screen has room.
- Every bottom sheet is themed, not only the ones the fork had touched.
- Small icons across the app are coloured by role, told from what they stand for.

#### The UI page folds
- The 白い熊 考直 UI page is now a list of folding sections, all folded at first, with › and ⌄ on the headings.
- A chip index at the top has one chip per section: a tap unfolds the section and scrolls to it, a long-press drags the chip, and the sections reorder to match.
- Order and fold state are remembered and exported.
- The first element is a pill that opens the app's own settings. Every row carries an icon.

#### Icons on rows that had none
28 rows upstream left without an icon now carry one, coloured by what the row does: the ten universal firewall rules, the WireGuard and RPN tunnel switches, the proxy screens and dialogs, the Tasker sheet, the bug-report sheet and the rule rows of the Network-log and DNS-log sheets.

#### Fixes
- The Roaming toggle of a blocked app is no longer repainted in the accent colour by the theme pass.

Built on the `v0.5.8` upstream tag. The engine is unchanged from 0.5.8+021. Builds +023 to +029 were test builds of this work and are not published separately.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+022 — 2026-11-19

### 白い熊 考直

**The Network and DNS logs are packed into tight two-line rows that are easier to scan.**

#### Two lines per entry
A log entry used to take three or four lines with wide gaps, so a folded screen showed four or five of them. Each entry is now two lines:

- **Network log** — line 1: time · domain · protocol · flag. Line 2: app · address with its port · data up/down · duration · hints.
- **DNS log** — line 1: time · name asked · resolver · flag. Line 2: app · record type · answer · latency · hints.

The text carries no font padding, the row padding at slider value 0 is 2 dp, and the expand chevron (and its column) is gone — tapping anywhere on the row opens the details, as before. The BLOCKED / ALLOWED tag no longer takes a line of its own; it leads line 2.

#### Easier to read at a glance
- In a host name the registrable domain is bold and the subdomain dimmed — `supl.platform.` dim, `dbankcloud.cn` bold — so the owner of a name stands out in a long list.
- The time is dim and uses equal-width digits, so it forms a straight column.
- Line 2 is three sizes smaller and in the Explanations colour, except the app name.
- A blocked entry is washed in the blocked colour (a maybe-blocked one in amber) in addition to its left bar, so a run of blocks reads as a band.
- The protocol and resolver labels are thin outlined pills, and are hidden when they have nothing to say.
- The separator's “Default” setting is a one-pixel hairline in the Explanations colour; an explicit width and colour are honoured as before.

#### The address shows its port
The address is now written with its port (`80.158.109.4:7275`, `[2a00::1]:443`). Before, a port appeared only when the app could name it (“HTTPS”); any other port was nowhere on the row. A connection with no domain shows its address on line 1 instead of leaving the line empty.

#### The filtered list is styled too
The Network list shown when the log is filtered to one app, and the app's own (Rethink) log, never received the fork's styling and rendered upstream's bare row. Both now use the same row as the main network log.

#### Log icon size
The log app icon was seeded at 70 dp, which alone would force the new row tall. A stored log icon size above 36 dp is reset once to 28 dp; the slider still goes higher.

Built on the `v0.5.8` upstream tag. The engine is unchanged from 0.5.8+021.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+021 — 2026-11-11

### 白い熊 考直

**Apps no longer get their connections reset on a Wi-Fi without IPv6, and the VPN no longer switches itself off in silence.**

#### IPv6 on a network that has none
With the IP version set to “IPv4 & IPv6” (the **Fixed** network policy selects it by itself), the tunnel offers IPv6 even on a Wi-Fi that has only IPv4. Apps that prefer IPv6 then connected to an address the engine could only reach over IPv6: the app's connection was accepted, the engine's own dial failed at once with “network is unreachable”, and the app saw its connection reset in the middle of the TLS handshake. Because it had already connected, it never tried the IPv4 address. Apps built on the system WebView showed it worst — a feed that failed completely on a clean start and only filled in after several refreshes — and other apps lost a few dozen connections an hour the same way.

The engine now also takes the name's IPv4 addresses for such a connection and tries them once every IPv6 address has failed, which takes a few milliseconds. It does this while the app says a family is missing on the network, or for 10 minutes after an IPv6 dial was refused for want of a route. On a network that does have IPv6 nothing changes: the IPv6 addresses are still tried first. The added addresses pass through the firewall like any others, so IP rules apply to them.

#### A self-stop is no longer silent
On 2026-11-09 the engine refused a link update after a three-second network loss, the VPN stopped itself, and it stayed off for six hours: the stop cleared “VPN wanted”, so the companion guard took it for a deliberate one. (Built as 0.5.8+020.)

- A refused restart is first retried as a full engine rebuild — a fresh tunnel and a new engine, three attempts at 2, 4 and 6 seconds — before the VPN gives up.
- The engine's own reason for refusing goes to the **VPN restarts** diagnostic trace.
- Every stop is recorded with its time, reason, error and whether you asked for it. This is always on, not a diagnostics switch.
- The guard intents' `KOJIKI_STATUS` answer carries `last_stop_user`, `last_stop_reason`, `last_stop_error` and `last_stop_at_ms`.
- A stop nobody asked for broadcasts `KOJIKI_VPN_STOPPED_UNEXPECTEDLY` (extras `reason`, `error`, `at_ms`), and the failure notification names the time and the reason.

Built on the `v0.5.8` upstream tag. The engine is the tag's (`d3d530ea3e`) with four fork patches; the IPv4 fallback is the new one.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+019 — 2026-11-08

### 白い熊 考直

**A spam-blocked name no longer restarts the engine, and the 白い熊 考直 UI page takes the black-yellow look.**

#### DNS watchdog: one blocked name is not a wedge
Quad9 answers HTTP 502 for every lookup of a name on its spam blocklist. One app retrying such a name could reach the watchdog's failure threshold and restart the engine for nothing — three false restarts on 2026-11-07 and 2026-11-08. An HTTP error status now counts only the first time a name draws it in the 3-minute window; many different names failing still counts as a wedge and is cured as before. (Shipped first in 0.5.8+018.)

#### The 白い熊 考直 UI page
- Every row you tap to do something is a full-width outlined pill, its explanation beneath it: **Export / Import…** is the main one (thick frame, bold); a › marks rows that open something (New tag, View trace, diagnostics Export); Reset, Dump threads now and Purge act in place.
- The automation token row is two pills: one copies the token (its shortened value shown beneath), the other regenerates it.
- Explained items have a bold yellow label, a dim-gold description in a smaller size and a thin dim-gold rule down their left edge. The diagnostics switches show their file in bold monospace (`dns.txt  ·  trace file`, `heap.hprof  ·  written with the next leak`).
- The dim gold is a new colour setting, **Explanations** (default `#C8C800`), carried by the appearance export.
- Minimal padding: switches no longer force a 48 dp row, and colour, slider, font and tag rows are tight. Sub-headings are bold.

Built on the `v0.5.8` upstream tag, same engine as 0.5.8+016.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+017 — 2026-11-07

### 白い熊 考直

**Every dialog button is a black-yellow pill.**

The fork's own dialogs and upstream's alerts now draw every button as an unfilled, fully rounded pill on the dialog's background: the main action (OK, Save, the one thing the dialog is for) with a 3 dp accent frame and bold text, every other action (Cancel, Hide, Close) with a 1.25 dp frame, and a disabled one at 38 % accent. The STOP progress box's **Hide** is a main pill too. Built on the `v0.5.8` upstream tag, same engine as 0.5.8+016.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+016 — 2026-11-07

### 白い熊 考直

**STOP stops, a quiet DNS wedge no longer lasts all night, the Google failover is temporary, and a companion app can now guard the VPN.**

#### STOP really stops
Pressing STOP could leave the VPN running, or bring it straight back. The app only noted that the VPN was no longer wanted once its service had fully gone, and in the seconds before that, everything that restarts the VPN still thought it was wanted. A network change three seconds after STOP rebuilt a whole new engine in the stopping service. Every return to the app (through the app lock) ran the home screen's auto-start, which kept the old service alive — a STOP that seemed to take 90 seconds. And if the tunnel's close had not started by the time the service shut down, it was dropped, leaving every app without a network for about four minutes.

Now STOP marks the VPN unwanted at once, and a stopping service refuses to rebuild its tunnel. A START that arrives while the old service is still winding down (from the tile or an automation) is replayed on a fresh service once the old one is gone. A safeguard closes the tunnel itself if the normal close has not run within 3 seconds. A stop that is not over within 0.4 s shows a progress box with a spinner, the current step and a seconds counter, and pressing the VPN button again only brings that box back.

#### A quiet DNS wedge is caught
DNS was dead all night without a single failed lookup being logged: questions reached the app and no answers came back, so the DNS watchdog — which counts failures — never noticed. It now also counts unanswered questions: three or more over 30 seconds with nothing answered is a stall, and the engine is restarted, with a notification and a thread dump.

#### The Google failover is temporary
When a wedge returned right after a restart, the watchdog switched DNS to Google — and nothing ever switched it back, so one bad half hour could leave the phone on Google for days without anyone noticing. It now remembers the DoH resolver you chose and goes back to it after 15 minutes. If that resolver wedges again within half an hour, the next stay on Google doubles (up to 8 hours). If you change the DNS setting yourself in the meantime, your choice wins. The plan survives an app update.

#### Guard intents for a companion watchdog
Four new intents let another app look after the VPN: **STATUS** (VPN wanted, tunnel up, stopping, underlying network, seconds since the last DNS answer, unanswered questions, stall, resolver and whether it is the temporary failover, each WireGuard tunnel's status and handshake age, version), **RECYCLE** (restart the engine), **VPN_STOP** and **VPN_START**. Each answers with a broadcast to the asking app once the step has actually happened — or after 20 seconds with `timeout`. Measured: engine restart about 1.6 s, stop about 0.3 s, start about 0.2 s. 白い熊 自由作業盤 uses them to probe the internet every 15 minutes and escalate — restart the engine, stop and start, force-stop — before raising a red alert. A refused request is answered too (`bad-token`, `automation-disabled`), so a wrong token can never look like a hung app.

#### One switch for every automation token
The firewall-rule and WireGuard intents used to demand the shared token always. They now follow the same **require token** switch as the backup door and the guard intents: off, none of them needs a token; on, all of them do.

#### Diagnostics
- **Thread dumps** — a new switch: when the app stalls (unanswered DNS, or a service still alive 5 s after STOP) every thread's stack is written to `threads.txt`, at most once a minute. A **Dump threads now** row writes one at any time.
- Traces moved to `Android/data/shiroikuma.kojiki/files/diag/`; anything left in the old `kojiki-diag/` is moved in on start.
- Under the switches: a **Stored** line (files, size, first and last entry), **Export** (copies every trace into a dated subdirectory of a directory you pick) and **Purge** (lists what will go, then deletes it).

#### Dialogs
The STOP progress box's **Hide** is the black-yellow pill (a thick yellow frame, never filled); fork dialogs can now use pills for their buttons.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+007 — 2026-11-02

### 白い熊 考直

**A tighter settings page.**

#### The 白い熊 考直 UI page, spaced like 白い熊 Jami's
The page wasted most of a folded screen on empty space: each level of nesting was indented a further 60 dp, so the controls under a sub-heading started 136 dp from the edge, and every row carried 12–14 dp of padding above and below. It now uses the same spacing as 白い熊 Jami's settings page. Section titles sit at 36 dp and each level is 18 dp deeper; switch rows take 10 dp above and 6 dp below, every other row 8 dp each way; section breaks and sub-headings are about half as tall. The whole page — Diagnostics included — fits roughly twice as much on screen, and nothing on it changed apart from the spacing.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+006 — 2026-11-02

### 白い熊 考直

**Connectivity comes back within seconds after an update, screens no longer pile up in memory, and diagnostics you can switch on.**

#### No more minutes offline after an update
With advanced DNS filtering on, apps connect to stand-in addresses that the engine maps back to the real host. That map is kept in memory only, so every restart of the app — installing an update, a crash, a force-stop — throws it away while apps still hold the old addresses. The engine then dialed each such address as if it were a real one and waited about 20 seconds for nothing. After one install the engine logged over a thousand such misses — several for each stuck connection — and most apps had no connectivity for about five minutes, until each happened to look its host up again.

A connection to a stand-in address the engine has no record of is now turned down at once, so the app looks the name up again and reconnects within seconds. It still reaches the firewall first, so it is logged like any other blocked flow. An address the engine still knows a domain for keeps going through the recovery path from earlier releases. The IPv6 stand-in range is used by nothing else and is always handled this way. The IPv4 one (`100.64.0.0/10`) is shared with carrier-grade NAT and overlay networks, so it is handled this way only while DNS filtering is producing stand-ins. This is a third patch to the engine, on top of the same `d3d530ea3e` base.

#### Screens no longer stay in memory after you close them
The theme code remembered each screen it had styled in a way that kept that screen alive for good, so every screen ever opened — with all its views — stayed in memory as long as the VPN ran. A process monitor showed 15 screens and about 2,000 views held with none of them open. They are now released when they close: the same round of opening and closing screens now leaves only the home screen and about 360 views.

#### Diagnostics
A new **Diagnostics** section at the end of Settings → Customize → 白い熊 考直 UI. Every switch is off by default, and off means nothing is recorded and nothing runs. Each one keeps a timestamped trace, capped at 512 KiB, that a **View trace** row shows on the page (with **Clear**), also readable with adb under `Android/data/shiroikuma.kojiki/files/kojiki-diag/`.

- **Screen leaks** — 15 seconds after a screen closes, records it if it is still held in memory. This is what found the leak above.
- **Heap dump on next leak** — one-shot: the next leak found also writes a heap dump beside the trace, then the switch turns itself off.
- **VPN restarts** — every engine start, recycle and stop with its reason, network changes, and how many connections still aim at stand-in addresses from before the restart, counted 60 seconds and 5 minutes after each start, with the first five named.
- **DNS watchdog** — every failed query, and each recycle or failover the watchdog performs. The per-query failure line no longer goes to the system log unless this switch is on; the watchdog's actions still always do.
- **WireGuard health** — each minute, per active tunnel: status, handshake age, bytes and the last error, written when something changes or a handshake is more than 3 minutes old, plus a line every 15 minutes.

### Upstream RethinkDNS v0.5.8
Nothing new: the same base as 0.5.8+001.

## 0.5.8+001 — 2026-10-30

### 白い熊 考直

**A new upstream release, carried over intact.**

#### Rebased onto v0.5.8
Every fork feature was replayed onto upstream's v0.5.8 release. Upstream's own additions come along with it: an option to use the network's own DNS while on a captive portal, a sheet to view and delete packet captures (a capture now stops by itself after about three hours), its own automation intents for starting, stopping, pausing and resuming the VPN and WireGuard tunnels, a fix for the floating text-selection toolbar on some devices, a fix that stops the proxy card reporting WireGuard as running when no tunnel is active, and a stricter duplicate-tunnel check that needs both the private key and a peer key to match.

Upstream's new automation intents use their own action names and do not touch the fork's `SET_APP_RULE` and `SET_WG_STATE`; both sets work side by side. Upstream's Tasker and packet-capture dialogs became bottom sheets this release, so the fork's versions of those two dialogs were dropped in favour of upstream's. The six new dialogs upstream added are drawn in the fork's bordered style like all the others.

#### A fourth collision in the database
Upstream's new migration adds IPv4 and IPv6 flags to its country table, and claims the same version number the fork's Snooping table already used. A phone on the fork's lineage would have skipped upstream's step and crashed on open with the country table missing its new columns.

The fork's migration moves up one, above upstream's whole chain, and adds those two columns itself when they are missing — alongside the three earlier reconciliations. A phone upgrading from any earlier build, and a fresh install, end up with the same schema.

#### The build, moved to Kotlin script
Upstream rewrote its whole Gradle build in Kotlin script this release. The fork's build logic — the fork's version numbering, its own app id, local signing, the de-Googled build, the self-built engine and the one-step `buildFoss` — was moved over in a single change. `buildFoss` now refuses to overwrite an APK that already exists, instead of quietly replacing it.

#### The engine, rebuilt on the new pin
The engine is firestack `d3d530ea3e`, exactly the version upstream pins for v0.5.8, carrying both fork patches: the DoH idle-pool fix and the ALG stale-mapping recovery. Both applied unchanged. Upstream still ships no HTTP/2 PING health checks, so the DoH patch is still needed. Built with Go 1.27.1 and NDK 30, the toolchain upstream moved to, and verified in the shipped APK.

### Upstream RethinkDNS v0.5.8
This release is the first of ours on `v0.5.8`. Upstream's notes for it:

#### 🌍 Lok 3

- _New_: Tasker/Macrodroid intents to automate start, stop, pause, resume *Advanced* mode WireGuards.
- _New_: *Configure -> Settings -> Packet capture* auto-turn off, auto-truncation, and manual delete option for `.pcap` captures.
- _New_: *Configure -> DNS -> Use System DNS on Captive Portals* to only use *System DNS* to get past captive portals auth.
- _New_: *IzzyOnDroid* flavour with a different package name (`com.celzero.bravedns.izzy`) to F-Droid (`com.celzero.bravedns`).
- _Improvement_: Reduced power use. Down from 5% - 10% to 2% to 3% in our tests.
- _Improvement_: Quick setting to bypass apps from RPN.
- _UI_: In *Advanced* mode, warn when client connects to the same WireGuard peer multiple times.
- _UI_: Text clipping issues on some devices.
- _Fix_: Handling of post-purchase device authorization and pre-purchase errors for RPN.

Note: *This is a fast-follow release, the last major release was [v057](https://github.com/celzero/rethink-app/releases/tag/v0.5.7).*

## 0.5.7+011 — 2026-10-30

### 白い熊 考直

**A frozen app keeps its rules, and a bypassed app looks like what it is.**

#### Freezing an app no longer wipes its firewall rules
Apps frozen with 白い熊 応用管理 are hidden from the system (and usually suspended and disabled as well). A hidden app does not show up when the app list asks Android which apps are installed — unless it asks in a particular way, which upstream did not. So every freeze looked like an uninstall. With “Remember uninstalled apps” off, which is the default, the app’s row was deleted together with its IP rules, domain rules and WireGuard/proxy binding. Unfreezing it then brought up the “new app installed” prompt, as if it had never been seen before.

The app list now asks for hidden apps too, and so it never mistakes a freeze for an uninstall. A frozen app keeps its row, its uid and every rule for as long as it sleeps, and waking it brings no prompt. An app that is really uninstalled — including one removed with its data kept — still leaves the list as before.

Apps that are hidden at the time of the update come back on the first refresh, quietly: an app that is frozen when it is first seen is not announced as new. Their rules from before this release are gone, though, because they were deleted earlier; set them again, or bring them back with an import.

#### Frozen apps are visible in the list
Every hidden, suspended or disabled app is marked at the end of its id line — **`· hidden`**, **`· suspended`** or **`· disabled`** — and its row is dimmed. A hidden app also shows its real icon now instead of the generic one. The states are re-read each time you open the list, so it follows whatever 応用管理 has frozen or woken in the meantime.

A new **Hidden / frozen** filter lists exactly those apps. It is a chip in the filter sheet beside “Has a note”, and a pill for the quick-filter bar, which you can place or hide like the others. As with every filter, the bulk-rule toolbar then acts on just those rows — so one tap can set a rule on everything that is currently frozen.

#### A bypassed app’s WiFi and data toggles read as allowed
Choosing **Bypass Universal** or **Bypass DNS & Firewall** sets the app to allowed on both WiFi and mobile data. Upstream then greyed both toggles out, which reads as “off” — the opposite of the truth. Now they stay lit, and each carries a small badge in its corner: the glyph of whichever bypass is on. You can see which of the two bypasses an app has from the list alone. Under the 白い熊 考直 UI theme the icon takes the “allowed” colour and the badge the bypass’s own colour from the theme page (yellow, unless you set one).

#### The rule intent no longer leaves an app bypassed and still blocked
Setting a bypass through the `SET_APP_RULE` automation intent kept the app’s previous WiFi/mobile-data setting. An app that had been blocked therefore came out bypassed *and* blocked, because the app’s own WiFi/data rule is checked before either bypass — and with the toggles drawn as allowed, nothing on screen said why. A bypass set by intent now sets both networks to allowed, as the buttons on the app screen and the bulk toolbar always did. An explicit `conn` extra still takes precedence.

#### Corrected firewall help
The help that opens on a long press of a bypass button said the app’s own WiFi and mobile-data toggles still block under a bypass. That cannot happen from the app’s own buttons, so the table and the note now say what really happens: a bypass sets both to allowed, and tapping one of them ends the bypass. The dialog’s warning against Exclude on Huawei/EMUI phones is gone too — the fork’s fallback resolver fixed that problem long ago, and Exclude works normally.

### Upstream RethinkDNS v0.5.7
Nothing new: the same base as 0.5.7+003.

## 0.5.7+009 — 2026-09-27

### 白い熊 考直

**The LAN setting stays where you put it.**

#### “Do not route Private IPs” stopped being switched off by every update
v0.5.7 brought a small piece of housekeeping with it: a migration that copies the retired “allow bypass” preference onto “Do not route Private IPs”. Upstream meant it to run once, on the release that retired the old setting.

Here it ran on every build. The routine carrying it is the one the app runs whenever it notices its own version has changed — which, on a phone that gets a new build most days, is every single install. So each delivery quietly put the setting back to off, and nothing said so; the only way to find out was to go and look at it.

It was blunter than a reset, too. The migration reads the preferences file under the *stock* app's name, and this fork does not have one, so it never found an old value to copy and simply wrote “off” every time — whatever the setting had been.

That switch is not cosmetic here. It is what keeps the home network outside the tunnel, so the phone reaches things on the LAN directly instead of routing them through the VPN and back, and it is the switch this fork hangs its WireGuard overlay pin on. With it forced off, the LAN quietly went back through the tunnel after every update, and the pin never came into play at all.

The migration is deleted, with a comment in its place recording exactly what it did and why it does not belong here, so the next upstream release cannot reintroduce it unnoticed.

### Upstream RethinkDNS v0.5.7
Nothing new: the same base as 0.5.7+003.

## 0.5.7+008 — 2026-09-27

### 白い熊 考直

**The pill row becomes yours.**

#### Find the apps you annotated
A **Has a note** filter, in the filter sheet and in the pill row. It asks the database directly rather than sifting the list afterwards, which is only possible because notes moved onto the app's own record in the last release — and it applies to the bulk-rule toolbar as well, so "select every app I have annotated, block it on metered" is two taps and acts on exactly the rows you can see. An active note filter says so on the "Showing…" line, like any other.

#### A pill row you arrange yourself
The row under the search field used to be eight fixed firewall pills, and everything else — installed, system, non-app, a category, one of your app groups, and now "has a note" — lived two taps deep in the filter sheet. Any of them can sit in the row now, **in the order you put them**, with the ones you never use hidden.

**Hold a pill and move it** to drag it somewhere else; **hold and let go** for its menu — clear this filter, hide this pill, or manage the whole set. Manage lists every possible pill with a tick, and a Reset that puts the row back the way it shipped. Until you change something, the row looks exactly as it did; a group or category made later simply appears at the end rather than hiding until you go looking.

Pills clear each other only within their own kind, which is what lets a mixed row behave: choosing a different firewall pill replaces the current one, while a group pill and the note pill switch on and off independently of it. Tapping an active firewall or installed/system pill now clears it back to *All* — the old row could not do that, because it always insisted on exactly one selection.

### Upstream RethinkDNS v0.5.7
Nothing new: the same base as 0.5.7+003.

## 0.5.7+005 — 2026-09-27

### 白い熊 考直

**One note per app, wherever you edit it.**

#### Notes folded onto upstream's own column
v0.5.7 added per-app notes of its own — a column on the app record, with a dialog on the app's detail screen — which left two separate stores for one idea: the fork's note on the list row, upstream's on the detail page, neither aware of the other.

They are now the same note. Writing it from the row or from the detail screen writes the same text, and both show it. Drawing a row also got cheaper along the way: the note arrives with the row rather than being looked up per line, and saving one re-renders the row by itself.

Your existing notes are folded across once, the first time the app list opens. That migration is careful about a single trap — an app it cannot find is treated as "not installed, keep this note aside", which is right once the app list has loaded and disastrous before it has: every note would have been set aside, the migration would have marked itself finished, and the notes would have disappeared from their rows. It refuses to run until the apps are loaded, and refuses to mark itself finished if any note fails to move.

#### A note that outlives the app
The fork used to keep notes in its own file, so uninstalling an app and installing it again brought the note back. A note living on the app's record dies with it — and the setting that would have kept the record is off unless you turn it on.

So a note is now set aside the moment its app is removed, and lands again when the app returns. The same waiting room holds notes that arrive from another phone for apps you have not installed yet: they wait by package name, and attach themselves when the app appears.

Backups are unaffected in both directions — the file format has not changed, so an archive written before this release restores onto it, and one written after restores onto an older build.

### Upstream RethinkDNS v0.5.7
Nothing new: the same base as 0.5.7+003.

## 0.5.7+003 — 2026-09-27

### 白い熊 考直

**A new upstream release — and the screen it tried to shrink.**

#### The whole screen, back again
Upstream v0.5.7 added a width cap aimed at tablets: on any window wider than 600dp it pins the app's content to 600dp and centres it. On a tri-fold that is not a tablet layout, it is a waste — unfolded, the phone is about 819dp wide, so every screen became a narrow column between wide black bars.

There turned out to be two independent caps, which is why the first fix only half worked. One is in code (`BaseActivity` applies the 600dp cap to every activity); the other is in the home screen's own layout — a 720dp cap plus a centring gravity on the card grid, and a second 720dp cap on the STOP row, present in both the normal and the wide layout. The bottom navigation sits outside the scrolling area and was never capped, which is why it alone still reached the edges while everything above it stopped short.

All of them are gone. Dialogs and bottom sheets keep their 600dp cap on purpose: a dialog narrower than the screen is ordinary, and the fork's bordered sheet already assumes an inset box.

#### Rebased onto v0.5.7
Upstream moved its **entire Kotlin source set** this release — the `full` source set no longer exists and all 246 of its files now live under `main`, while the wide home-screen layout changed qualifier. Every fork feature was replayed onto the new layout; the home screen was rebuilt upstream as a constraint chain, so the Snooping card was re-placed by hand in both layouts.

Two fork changes did not survive, deliberately. The tappable "Apps" card title is **dropped as obsolete**: upstream's redesign puts the click on the card itself and leaves the title an ordinary label, so it no longer swallows the tap. And upstream grew **its own app-list sort** (name, package, uid) with chips in the filter sheet — but the fork's sort is a superset, adding *data used* and a reversible direction, so the fork keeps its own and the new chips, which drove nothing, were removed rather than left as dead controls.

Upstream also grew **its own per-app notes**, on the app detail screen. The fork's notes live on the list row and are untouched; the two coexist.

#### A third collision in the database
Every upstream release that adds a database migration collides with the fork's, because both claim the same version number for different schemas — and this time upstream also **renumbered its own chain**, so the number that used to create one table now adds another. A device on the fork's lineage would have skipped upstream's new `notes` column entirely and crashed on open.

The fork's migration now sits above upstream's whole chain and reconciles what either lineage may have missed — the notes column and its length triggers, and the two older reconciliations — so a phone upgrading from any earlier build, and a fresh install, converge on the same schema.

#### The engine, rebuilt on the new pin
The engine is firestack `c4a33649be`, exactly the version upstream pins for v0.5.7, carrying both fork patches: the DoH idle-pool fix and the ALG stale-mapping recovery. Upstream still ships no HTTP/2 PING health-checks, so the DoH patch stays load-bearing. Verified in the shipped APK rather than assumed.

### Upstream RethinkDNS v0.5.7
This release is the first of ours on `v0.5.7`. Upstream's notes for it:

#### 🌍 Lok 2

- *UI*: A new, re-designed homescreen.
- *UI*: Re-designed all RPN screens, including country selection, connection stats, and multi-hop setup.
- *UI*: A new, re-designed *Stats*: On-device blocklists stats, country map, and pie charts... mmm.
- *New*: Allowed / blocked domain & IP stats grouped by app and time.
- *New*: Universal *trust / allow* rules for domains and IPs.
- *New*: 3 new Smart DNS preset *filters*: Privacy, Security, and Family.
- *Fix*: Re-enforce *trust / allowed* Universal (global) domain and IP rules.
- *Improvement*: UI changes to accommodate *Foldables*.
- *Improvement*: Soon-to-be-defunct Mullvad DNS replaced with equivalent ControlD endpoints.
- *Improvement*: Notes, filtering, and sorting for *Configure -> Apps* list.

*Note*: This release removes Crashlytics from GitHub/Website flavours, first added in [`v055u`](https://github.com/celzero/rethink-app/releases/tag/v0.5.5u).

## 0.5.6+034 — 2026-09-24

### 白い熊 考直

**Apps that could not connect until you turned the VPN off — and a per-app log that can show you why.**

#### The connections that died with nothing written down
For days, apps would intermittently fail to reach anything, and switching 考直 off connected them instantly. The app's own logs showed nothing at all: no blocked row, no rule, not even a failed attempt. The engine was dropping those flows *before* the firewall ever saw them, so there was nothing to record.

The cause is in the DNS ALG — the “Advanced DNS filtering” option that hands every answer a synthetic address so a connection can still be tied to the domain that produced it. The engine keeps two facts about such an address: that it exists, and what it maps to. The first never expires for the life of the tunnel; the second expires with the DNS answer, and always sooner. Once an app dialled a synthetic address in that gap — its own cache holding the address well past the answer's lifetime — the engine recognised the address, found no addresses and no domain behind it, and blocked the flow outright. The app retried the same cached address and failed the same way, until something made it re-resolve. That is the fluctuation.

Upstream's own code calls that empty result *“a way to signal that the alg mapping is stale”* and expects the caller to re-resolve. The caller tried — but only from the domain list that had expired along with everything else, so it had nothing to re-resolve and fell through to the block. Two more things it never used sat right there: the probable domains it had already computed a few lines earlier and then discarded, and the twenty-four hours of expired mappings the ALG deliberately retains but never serves while translation is on.

#### Recover the flow, then let the rules decide
The fork's engine now walks all three sources — authoritative, probable, then the stale reserve — re-resolves the domain and dials the current addresses, falling back to the last known addresses only if no name resolves at all. The domain that actually resolved is attached to the flow, because the firewall binds domain rules to that field and merely logs the probable one.

And it no longer short-circuits. A flow that still has nothing to dial now goes to the firewall anyway and is blocked *after* it — so the drop is attributed, carries a connection id, appears in the network log, and is governed by your own rules instead of vanishing. Blocklist enforcement is deliberately untouched: it rides on the unspecified addresses inside the answer, which a re-resolution reproduces, so a blocked domain stays blocked through the new path.

Verified on the phone against a mapping seven minutes dead: what used to be a refused connection now returns `200`, while a domain carrying a block rule is still refused through the very same stale address, and an unblocked one alongside it still connects.

This is an upstream defect, live on celzero's default branch and not previously reported; two field reports (rethink-app #2602 and #3065) carry the same signature undiagnosed. The engine patch sits on our own branch, to be offered upstream.

#### A time-ordered log for one app
An app's page listed only aggregates — top active connections, most contacted providers, domains and addresses. Counts and totals, no access times, and the sparse entries buried under the busy ones. The full Network and DNS logs have always carried every row with its timestamp, rule and details; the app page simply had no door to them.

It has one now: a **Connection log** row with **Network** and **DNS** chips, each opening the full log already filtered to that app.

#### Two filters that were only pretending to filter
Building that door exposed two bugs in the existing per-app filter — the one behind tapping an app's icon inside the log, which was broken in exactly the same ways.

The merged log ignored the uid filter completely. The unmerged path honoured it; the merged path — which is the default — walked straight past it, so the search box would show the app while the list showed everyone. It now has the query it was missing.

And the debounced search flow replayed its initial empty value to every new collector, which called the filter setter and quietly dropped a just-applied app filter about a third of a second after the screen opened. Invisible when a tap applied the filter long after that moment; fatal for a link that applies it as the screen is built. The replay is now ignored while an app filter is active — clearing the search box by hand still drops it, as before.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+030 — 2026-09-13

### 白い熊 考直

**A restored rule is now announced as the rule it is — not as “blocked”.**

#### The notification that contradicted the app list
Install an app on a phone whose configuration was just imported, and the parked rule for that package is applied the moment the row is created — the app comes up allowed, or bypassing, or excluded, exactly as the export said. The notification that fired right afterwards said the opposite: “白い熊 考直 blocked recently installed app, X”, with ALLOW / KEEP BLOCKING buttons underneath. Stock Rethink only ever *blocks* a new app, so its text never had to ask what happened; the fork changed what happens and never told the notification. An app restored as allowed was announced as blocked, and the one button that looked like a fix would have done nothing.

#### The inserter reports, the notification reads the row
The parked-rule step now says whether it applied anything, and both inserters pass that up to the notification, which reads the rule off the row it has just persisted and states it: *allowed*, *blocked*, *blocked on metered (mobile) networks*, *bypasses universal firewall rules*, *excluded from dns and firewall*, *isolated*, *bypasses dns & firewall rules* — the same words the app list prints under each row, so the two can no longer disagree — plus “excluded from proxies” when that flag came with it. The title becomes “Saved rule restored”, since no action is required. The fork-only sentences live in Kotlin rather than in upstream’s translated `strings.xml`, which is one fewer file to reconcile at the next rebase.

#### Buttons that fit the rule
Stock’s two actions set “allow” or “block on both” outright, which is fine for the one rule stock ever produces and wrong for most of the others. A restored plain block keeps ALLOW / KEEP BLOCKING; a restored plain allow gets the mirror pair, KEEP ALLOWING / BLOCK; anything else — a partial block, a bypass, an exclusion, isolation — gets no buttons at all, because either one would have silently downgraded the rule to something the export never said. Tapping the body still opens the app’s page. When more than five apps arrive in one refresh, the batch notification now counts how many got a saved rule back and what the rest were given.

#### Two smaller things
The synthetic non-app rows — root, `SYSTEM`, any uid no package accounts for — never received a parked rule on creation, even though they are the rows most worth annotating (“do not block, DNS dies”); they do now. And a restored rule is announced even when “block newly installed apps” is off: it reports something that happened, not a decision waiting to be made, and confirming that a restore worked is exactly what one wants from a fresh phone. Apps without a saved rule behave precisely as stock.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+029 — 2026-09-11

### 白い熊 考直

**The bordered box that `0.5.6+013` promised every dialog is now actually drawn.**

#### A border that was there and could not be seen
`0.5.6+013` routed all of upstream's alerts through the fork's builder and painted a 2 dp accent stroke on `parentPanel`, the alert's single outer container. On the phone, every one of those dialogs came up as a plain black box — the accessibility-permission prompt on the Universal screen being the one that finally got a screenshot. Zoomed in, that screenshot shows a hairline yellow arc at each corner and nothing along the edges: the border was painted, and then covered.

#### Who was covering it
The dialog theme behind 125 of the 135 alerts carries `android:background=?attr/colorSurface`, and a theme's `android:background` is not applied to “the dialog” — the inflater stamps it on **every view** inflated under that theme. `0.5.6+013` cleared it from the four panels it knew about; the title row, the message scroller, the scroller's inner layout, the message text and the button bar each kept an opaque, full-width black rectangle and painted it over the stroke, which lived in the panel's *background*. Only the corner slivers those square rectangles could not reach survived.

#### Three changes, one box
The stroke is now the panel's **foreground**, drawn above every child, so nothing inside the dialog can paint over it. The theme-stamped fills are **stripped** — only that one resolved colour, so a card, a button, a ripple or anything an owner set on purpose is untouched — which also means the box shows the *configured* fill rather than the palette's static one. And the panel **clips its children to the rounded outline**, so a list row created after the pass cannot poke a square corner out of the box. Material's own surface underneath is recoloured to the same fill with its elevation overlay zeroed, so nothing grey or olive peeks where its 28 dp rounding differs from the box's 18 dp. The geometry is `KojikiDialog`'s, so the fork's own dialogs and upstream's alerts now read identically.

#### The ones the sweep had missed
Three plain `AlertDialog.Builder` sites had survived `0.5.6+013` — the app-rule **token** dialog, the *adv taster* dialog and the RPN server-removal dialog — and use the fork's builder now. `WgSsidDialog` and `RpnSsidDialog`, a card floating in a transparent window, get the same box through a new `CustomUi.themeCardDialog`. A dead second border path, left over from before the sweep, is gone.

#### Left as they are, on purpose
The full-screen `Dialog` subclasses — the WireGuard include-apps picker, add-peer, the DNSCrypt relays, the hop dialogs, the custom LAN IP — are given the *activity* theme, fill the screen and read as pages, not boxes; a border there would hug the screen edges, the same reason the bottom sheets carry theirs on an inset content box instead. Popup menus and spinner dropdowns are not dialogs either.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+028 — 2026-09-11

### 白い熊 考直

**The WireGuard tunnel is back in the backup. It had been missing since July.**

#### A backup that said “done” and carried no tunnel
A restore onto a new phone came up with every firewall rule, every note, every group, the DNS endpoint, the blocklist selection — and no WireGuard proxy. The ZIP was to blame, not the import: its `wireguard.json` was two bytes long, `[]`. Pulling the older archives off the phone dated it precisely. The export of 2026‑06‑19 still held the tunnel — name, full config, lockdown flag, six bound apps. Every export after the move to the 0.5.5y base — 2026‑07‑24, 2026‑08‑24, 2026‑09‑03 — held an empty list. For ten weeks the category was ticked, the progress line counted it, the summary reported it, and nothing was in it.

#### What changed underneath
Upstream had stopped encrypting the WireGuard config files. From the 0.5.5y base onward they are plain text on disk, with a one-time migration that decrypts the old ones the first time the manager loads. The fork’s exporter never learned this: it still opened each file through the encrypted reader, which throws on a plaintext file — and the surrounding `catch`, written for the case of a config that genuinely could not be read, logged a warning behind the gated logger, treated the config as empty, and skipped the tunnel. A correct fallback for a broken file became a silent drop of every good one.

#### The fix, and the fallback that stays
The exporter now reads a config as plain text when the file looks like one (the same test the migration itself uses), and reaches for the encrypted reader only for a file the migration has not converted yet. A tunnel that still comes back empty is logged **by name** rather than vanishing from the count. The import side was never broken — replace-all, activation, lockdown and catch-all flags, app bindings by package name — it simply had nothing to import.

#### If a restore already left the tunnel behind
The 2026‑06‑19 export is the last one that has it, and the WireGuard category can be imported from that ZIP alone with the other categories unticked. Better: install this build on the phone that still runs the tunnel, export again, and check that `wireguard.json` is no longer `[]` before importing. Two things noticed along the way: a tunnel gets a **new id** on import, so anything switching it by intent should address it by **name**, which the intent accepts; and an automation task that sends an explicit category list captured before per-app notes and groups existed will not export them either — re-list the categories on the calling side.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+027 — 2026-09-04

### 白い熊 考直

**The backup can now be driven from outside the app — and survive the phone being wiped.**

#### A pasted secret cannot survive a factory reset
The automation this app already answered was gated by a 48-character token: you copied it out of 考直's settings and pasted it into whatever was going to drive the backup. That works right up until the moment it matters most. A wiped phone has no pasted token, no configured anything — and putting the phone back is precisely when you want a companion app to reinstall 考直 and hand it its own configuration back. A gate that only works once the phone is already set up is no gate for setting the phone up.

So the master switch now ships **on**, and the token became a separate switch that ships **off**, with its row hidden until you ask for it. A caller that still sends a token to an app no longer asking for one is **served, not refused** — tokens live in task arguments that outlive the setting they were pasted for, and rejecting them would turn one switch being off into half a backup run mysteriously failing. Both checks now live in a single function, so “automation disabled” and “bad token” cannot drift apart between the paths that report them.

#### What replaces the token: knowing who is calling
A broadcast cannot tell you who sent it, and the caller is the one naming where the export gets written — so removing the token needed something better than a `shiroikuma.*` name check, which is not an identity at all: package names are not a namespace anyone owns, and a sideloaded app may call itself anything it likes. Since the caller supplies the destination, a prefix test would have handed such an app the complete data of every sister app in turn — weaker than the token it replaced.

The app therefore answers a **content provider** that asks the framework three questions, each because the one before it is insufficient: an **exact** package name from a short list; the uid the **kernel** reports, since a package may declare an attribution it does not own; and the caller's **signing certificate** against a pinned hash, which is what covers the case a clean phone makes unavoidable — whichever caller is not installed yet is a name anyone can take.

#### The data moves through an open file, not a folder
The caller opens the destination itself and passes the open file; 考直 writes bytes into it and does nothing else. Handing over a folder path would have broken three things at once in a backup app: a backup is not a stable directory while it is being assembled and gets renamed on commit; encryption is applied per file it knows about, so a file dropped in from outside would sit in plaintext inside an otherwise encrypted archive; and the integrity manifest is built the same way, so a corrupted archive would come back at restore with no complaint. An open file also stops being usable the moment it is closed, which a folder never does.

Restore is only offered here, never as a broadcast — an import overwrites every firewall rule in the app, and the broadcast side is deliberately open.

#### A restore that reported success and lost your rules
Found while building the above, and worth stating plainly because it was silent. The companion app force-stops 考直 the instant an import reports success — deliberately, because an app shut down normally writes its cached settings back out over the import that just happened. The consequence is that anything 考直 had merely *queued* to disk at that moment died with the process, and the restore reported success over rules that were never written.

Fixing the app's own writes was not enough: the settings layer queues its own writes internally, and so does the store where **rules for not-yet-installed apps** wait — which is the clean-phone path specifically, the exact case this feature exists for. Every preferences file is now flushed synchronously before the answer goes out, not after.

#### Two more that would only have shown up in use
A caller retrying with a stale job id **crashed the app**: the background worker returned early without first entering the foreground state the platform requires of it once started that way. And the door read its own settings through the app's dependency graph, which is not yet built when a provider call is what starts the process — on a clean phone that would have answered a polite refusal instead of a backup, which is worse than a crash, because it looks like a deliberate no.

#### What did not change
**Setting a firewall rule and switching a WireGuard tunnel still require the token, unconditionally.** They are acting operations — they change what this device does on the network — rather than data access, and the clean-phone argument has no force for them: putting a wiped phone back never requires changing a firewall rule from it. Only the backup-side operations relaxed.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+025 — 2026-08-24

### 白い熊 考直

**Three buttons decide how an app is filtered. The app now says what they do.**

#### One sentence, on one of three buttons
An app's firewall row offers **Bypass DNS & Firewall**, **Bypass Universal** and **Exclude**, and the distance between them is the whole question: one keeps the resolver and drops the filtering, one keeps the filtering and drops the global rules, one takes the app out of the tunnel entirely. Upstream documents this with a single platform tooltip, attached to the first of the three, which raises a white unthemed box, prints one sentence, and disappears — on a black-and-yellow build it reads as a glitch more than a help.

Long-pressing any of the three now opens a scrollable, near-full-screen dialog in the fork's own bordered box, on the app's own screen **and** on the app-list bulk toolbar where the same three actions apply to a whole filtered set. The pressed button leads with its own paragraph; the other two follow, because the point of the dialog is the contrast between them.

#### The table is read off the code, not off the labels
Beneath the paragraphs is a rule-by-rule table — every DNS stage, every universal firewall toggle, the rules set on the app itself, and the tunnel-level consequences — showing for each whether the rule still applies, is waived, or cannot apply at all. It was derived by reading the firewall's decision order rather than the button names, and two of its rows contradict what the labels imply:

- **Both** bypasses waive “block when app is not in use” **and** “block when device is locked”. Both branches return before those checks are ever reached, so neither toggle can touch an app carrying either status. It is easy to assume only one of them goes that far; neither does less.
- **Neither** bypass lifts the app's own **WiFi / mobile-data** toggles. Those are tested earlier than either bypass, so an app set to Bypass DNS & Firewall *and* “block on mobile data” is still blocked on mobile data.

The genuine asymmetry is on the DNS side, and the table states it plainly: a Bypass Universal app still has its blocklisted domains blocked, and still has port 53 trapped by “prevent DNS leaks”, while Bypass DNS & Firewall escapes both. Five notes carry the exceptions — including the one universal rule that survives Bypass Universal (a **Trust** domain rule), and why Android's own lockdown makes Exclude a no-op.

#### Small things that made it possible
The fork's dialog already draws its own bordered box, since a Material alert has no single outer surface to stroke; it grew one parameter — how much of the screen the scrolling area may claim — defaulted so that every existing dialog is unmoved, and placed so that no call site changed. The explainer's prose lives in the Kotlin file rather than in `strings.xml`: it is fork-only and English-only, and keeping it out of upstream's translated resource file is one less conflict at every rebase. Upstream's own “explain before the first enable” guard, which used to poke the tooltip on the first tap, now opens the same dialog.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+021 — 2026-08-21

### 白い熊 考直

**The local network leaves by the local interface — without cutting the way home.**

#### 0.67 MB/s across the room
With the phone and the PC on the same WiFi, everything between them still went out to a WireGuard hub on the public internet and came back, because the tunnel's routing table held a bare `default` and so claimed `192.168.1.37` along with everything else. Both legs shared the one home uplink: **0.67 MB/s**, against 18.6 over a USB cable. The service on the phone was never the problem — inbound packets arrived on `wlan0` perfectly well; the *reply* was what went into the tunnel and never came out.

Worth recording, because it sent the diagnosis down a false trail: `ping -I wlan0` proves nothing here. `-I` sets the source address, not the route, so the packet still enters the tunnel with the wrong source and fails whether or not the theory being tested is right. The routing table is the evidence.

#### Stock has the switch, and as shipped it is a trap
Upstream ships **Configure → VPN → “Do not route Private IPs”** (off by default), which replaces the tunnel's `0.0.0.0/0` with `0.0.0.0/0` minus the private ranges. That is the right mechanism, and here it is the only one: `VpnService.excludeRoute` needs Android 13, and this phone runs 12.

But it subtracts **every** private range at once, `10.0.0.0/8` included — and the WireGuard overlay carrying this phone's reverse-ssh path home lives at `10.9.0.2`. Turn the switch on as shipped and that address goes to the home router, which drops it: the LAN gets faster and the phone becomes unreachable the moment it leaves the house. The one thing that had to keep working is precisely what it breaks.

#### Pin the overlay, subtract the rest
So the fork keeps `10/8` excluded and pins `10.9.0.0/24` straight back into the tunnel — the same manoeuvre the routing code already performs a few lines further down for the tunnel's own `10.111.222.x`, with longest-prefix match settling which wins. The obvious alternative, dropping `10/8` from the exclusion list, was rejected: it does not fix the bug so much as relocate it to whichever 10.x hotel or office LAN you walk into next.

Confirmed on-device: the LAN and the router resolve to `wlan0`, the overlay and the hub and the internet stay on the tunnel, `10.9.0.0/24` appears in the tunnel's table beside `10.111.222.x` with the bare default gone, and the reverse tunnel survives the change. Throughput across the room went **0.67 MB/s → roughly 2–8 up and 13–23 down** (one identical incompressible file, no storage at either end). The remaining up/down asymmetry is not the tunnel, the phone or the air — it is the sending PC's own WiFi transmit path, which caps everything that machine sends, to a hub on the internet just as much as to the phone. The switch is meant to stay on from now on; there is nothing to remember before leaving.

Two conditions it rests on, both written into `CLAUDE.md` for the next rebase: Android's own lockdown must stay off — always-on plus “block connections without VPN” makes the OS blackhole excluded routes, and upstream's `TODO: vpn lockdown mode is not handled` sits in that very function — and the overlay prefix is a constant, so if the network renumbers, the constant moves with it.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+020 — 2026-08-14

### 白い熊 考直

**A firewall rule cannot name an app — so the app list stops pretending it can.**

#### Shared uids, on the row
Android hands the network stack a **uid**, never a package: `VpnService`'s allow/disallow lists are uid ranges, the kernel's socket owner is a uid, and the Go engine's flow callback is answered with a uid. Packages that share one — `android.uid.system`, uid 1000, which on a Huawei is a dozen `com.huawei.*` services — are a *single* principal, and no rule can tell them apart. The app's own tables have always agreed: firewall rules key on uid, domain and IP rules on `(uid, domain)` and `(uid, ip, port, protocol)`.

The list did not say so. It showed those packages as ordinary separate rows, down to identical byte counts — accounting is per-uid too — so a row implied a per-app decision the model cannot make. Every row's id line now carries **`×11`** in the accent when eleven packages share its uid. It sits at the front of the line, where an ellipsized package name cannot swallow it, and rides the row's existing background bind, so it costs nothing on the main thread.

#### The question, restated as *why*
Upstream already refused to apply such a rule silently: it asked first and listed the other apps. What it never explained was the mechanism — and it asked inside a Material alert, which under this theme has no border at all and whose body was a bare list.

Both per-app paths — the row's wifi/data toggles, and every rule on an app's own page — now ask in the fork's bordered dialog, titled `uid 1000 · 11 apps`, stating plainly that Android binds a rule to the uid and that under one uid these apps cannot be ruled apart, then listing them, then naming the one axis that *does* discriminate below the uid: rule the destinations instead, with per-app domain and IP rules. The affirmative button keeps its per-rule label, so it still reads as the change being made.

#### The bulk toolbar's blind spot
The toolbar acts on whatever the filter selects — but the rules it writes bind to uids, so a rule aimed at a group containing one Huawei service also lands on the other ten, however far outside the filter they sit. That spill is now computed before the confirm dialog appears and named in it: how many apps outside the selection sit under a uid that is inside it, and which ones.

None of this creates enforcement Android does not have. It stops the list implying enforcement Android does not have.

#### The filter sheet's buttons are legible
Clear and Apply rendered as blank yellow bricks — accent text on an accent slab, because Material fills a plain button from `colorPrimary`, which under this theme *is* the accent. They now take the same inversion as the FABs and the start button: black fill, accent border, accent label, deliberately not chip-shaped (square-ish corners, a heavier border) so they never read as one more filter chip in the rows above them.

The border is drawn as a foreground overlay rather than through the button's own stroke API, which silently does nothing once a button's background has been replaced — the first attempt turned the fill black and left no border at all.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+017 — 2026-08-14

### 白い熊 考直

**The apps view tells you the uid, and finally lets you sort it.**

#### The uid leads every row
The row's id line now reads `10050 · yqtrack.app`. The uid is the number every adb command, connection log and firewall rule actually speaks in, so having to open an app's page to find it was a small tax paid over and over.

The synthetic `no_package_<uid>` rows gain the most: their “package name” is a placeholder, so that line used to be **empty** on precisely the rows that are hardest to identify — root, `SYSTEM`, and any uid whose traffic no package accounts for. They now print the uid alone.

#### A sort order you choose
A sort glyph sits beside the filter icon and opens a dialog with four keys — **app name · package id · uid · data used**. The active key is drawn in the accent colour with its direction arrow, and **tapping it again reverses the order**. The choice is persisted in its own preferences file, so a sort picked once outlives the activity and the app; a long-press on the glyph names the order in force.

It sits in the header rather than in the filter sheet on purpose: the sheet's chip sections already fill a folded screen, and sort is a one-tap decision, not a multi-select. The fast-scroll bubble follows the key too — a uid while sorted by uid, a byte count while sorted by data — instead of always showing a letter that means nothing in that order.

#### Why it had to become SQL
A paged list cannot be re-sorted in Kotlin: each page is fetched independently, so a post-query sort only ever sorts *within* a page. The order therefore had to move into the query.

Upstream ships **six** paged queries for this list — all / installed / system, each with and without a category filter — every one of them hard-ordered by `lower(appName)`. They collapse here into a single fork query whose `ORDER BY` is driven by two bound parameters through the standard SQLite `CASE` idiom, with `lower(appName)` closing the list as the tie-breaker so rows sharing a uid keep a stable, readable order. The app type and the “no category selected” case became parameters rather than separate methods. Nothing else about the list changed: the group filter, the Non-app filter and the bulk-rule toolbar all still work on top of it.

#### The icon that wasn't there
The first build shipped the sort control invisible. Every glyph in this app is a **stroke** drawing — `?attr/svgFillColor` is `@android:color/transparent` in all six themes — and the Custom theme could not rescue a filled one either, since its icon tint is `setColorFilter` (SRC_ATOP), which keeps the source's alpha. Transparent stays transparent. The icon is drawn in stroke now, at the same weight as the refresh and filter icons beside it.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+015 — 2026-08-14

### 白い熊 考直

**The app name never truncates, and the package id gets a line of its own.**

The note pill shares the label line with the app label — and the label carried the package id as well, so the note only ever got whatever the id left over. Making room for the note by shrinking the label just cut the app's name off instead (`HMS C…`). Both halves of that are now fixed at the root.

#### The package id moved to its own line
It sits under the app name, smaller, and keeps every bit of its configurability from the 白い熊 考直 UI page — size, colour, font family, weight and italic — with the same fallbacks it always had: an unset size tracks the app name's at the id scale, and an unset colour is a dimmed copy of the name's, so it still follows the per-type user/system name colours by itself. It is a real view now rather than a span inside the label, and joins the row's other bind-time-styled views in the theme walk's skip list.

The point is not the id: it is that the label line is now short, so the note can have most of the row without the name giving up anything.

#### The name is structurally un-shrinkable
The line's weight moved off the app name and onto a **spacer** between the name and the pill. The spacer absorbs the slack — which is what holds the pill against the right edge — and because the name carries no weight, `LinearLayout` has nothing to take from it when space runs short. It always shows in full, and no more. The note's own `maxWidth` is what keeps a very long note from running past the spacer and being clipped.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+013 — 2026-08-14

### 白い熊 考直

**Every dialog in the app now wears the fork's bordered box — not just the fork's own.**

`0.5.6+012` gave the fork's dialogs a single rounded, accent-bordered box and left upstream's ~144 alerts as Material drew them. This finishes the job: all of them are routed through a new **`KojikiAlertDialogBuilder`**, a drop-in subclass of `MaterialAlertDialogBuilder`.

A subclass rather than a rewrite, deliberately. Every existing builder chain — `setItems`, `setMultiChoiceItems`, `setSingleChoiceItems`, `setView`, adapters, custom listeners — keeps working untouched, and each call site changes by exactly one identifier. That is the difference between a mechanical sweep over 69 upstream-owned files and hand-porting 144 dialogs, which would conflict on every rebase.

The border is painted on **`parentPanel`** — AppCompat's single outer container of the alert layout — with `topPanel`, `contentPanel`, `customPanel` and `buttonPanel` cleared, so exactly one border is drawn and the box keeps its corners. Painting a plain view background is deterministic, which neither theme attribute is: `android:windowBackground` is replaced by `MaterialAlertDialogBuilder.create()` at show time, and `android:background` is applied to each panel separately and renders three stacked bordered boxes.

The hook is an **attach-state listener rather than `setOnShowListener`**, because several call sites set a show-listener of their own and would have silently replaced ours. Off the Custom theme the whole mechanism is inert and every dialog renders exactly as upstream drew it.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+012 — 2026-08-14

### 白い熊 考直

**The apps view gains per-app notes and app groups — 白い熊 応用管理's two annotations, in kojiki's terms — and the groups turn the bulk-rule toolbar into a per-group weapon.**

#### Per-app notes
Free text per app, for the thing the rule itself can never say: *why*. “Do not exclude — DNS dies on this phone.” “Needed for Hikvision.” The row's label line ends in a pill: when the app has a note it holds the note glyph plus the note's own text on one ellipsized line, drawn at low alpha so it reads as a margin note rather than a second title; when it has none it is the glyph alone, and the full text is always a long-press away as a tooltip. Tapping opens a pre-filled multi-line dialog, and **saving it blank deletes the note** — 応用管理's exact contract.

Notes are keyed by **package name**, never uid, in their own preferences file, so they survive reinstalls and travel through Export/Import untouched.

#### App groups (profiles)
Named sets of apps — 仕事, 通信, whatever you need — shown as outlined pills on the row's bottom line, sharing the traffic-counter line so they cost the row no extra height. **Tap a pill** and the whole list filters to that group; **long-press** and the app leaves it. The trailing “+” opens a membership checklist with a *New group…* action; long-pressing it manages the group list itself (rename, delete). The filter sheet gains a **Groups** chip section and a **Manage** action of its own.

The payoff is the bulk-rule toolbar. It has always acted on whatever the current filter selects — so filtering to a group aims *the entire toolbar* at that group: **one tap on a pill, one on “block on metered”, and the whole group is done.**

Group membership is keyed by package name too, and both the filter and the bulk path are applied as **post-query filters** rather than SQL. That is deliberate: not one upstream DAO query is touched, so this cannot conflict on a rebase.

#### Notes and groups on the uid-only rows — carried, but never trusted
The synthetic `no_package_<uid>` rows (root — shown as **ANDROID** — `SYSTEM`, and any uid whose traffic no package accounts for) get notes and groups as well. They are, after all, exactly the rows that most deserve a “do not block, DNS dies” annotation.

Their key is a uid wearing a package's name, so it means something only on the device it was made on. Export therefore carries the label each key had, and **import prefixes a ⚠ marker note** naming what it used to be — *“Imported: this was ‘ANDROID’ (uid 0) on the other device — check it still applies.”* A row that carried only group membership gets that note created for it, because membership arriving silently is the whole hazard. The marker is idempotent, so importing the same backup twice never stacks it.

A new **Non-app** top-level filter lists those rows, so you can see how many there are before touching any of them.

#### Both stores are Export/Import categories
**App notes** and **App groups** join the category list, on by default, exported and imported like everything else.

#### Dialogs draw their own border now
The fork's dialogs are drawn by a new `KojikiDialog`: one rounded, accent-bordered black box holding the title, the content and a right-aligned button row, with the content area clamped so a long list scrolls inside the box instead of pushing the buttons off screen.

This replaces two failed attempts at doing it from the theme, both recorded in the style so they are not tried again: `android:windowBackground` is **replaced** by `MaterialAlertDialogBuilder.create()` at show time, so a border set there is discarded outright; and `android:background` is applied to the alert's title, content and button panels *individually*, which renders three stacked bordered boxes with clipped corners. A Material alert simply has no single outer surface for a theme to stroke.

#### The filter sheet in black and yellow
The apps-view filter sheet now carries the fork's look: an accent border on an **inset content box** — a full-width panel's side strokes land at the screen edge and are clipped — with its chips, buttons and text restyled by the new `CustomUi.applyToDialogTree`, which extends the Custom-theme pass into a dialog's own window (the activity tree-walk never reaches one). `BottomSheetDialogThemeKojikiCustom` also stopped being an empty extension of the true-black theme and now mirrors the activity theme's yellow palette, so **every** sheet reads black/yellow rather than inheriting the parent theme's green accent.

#### Two row-layout traps, fixed
- **Rows were silently clipping their own text.** `firewall_app_details_ll` was `0dp` high, so the row's height came only from the 48 dp toggles and a 72 dp minimum — anything taller was cut off mid-glyph. It is `wrap_content` now.
- **The gaps between rows were invisible shadow.** `cardUseCompatPadding` reserves its padding from **`maxCardElevation`, not the current elevation**, so zeroing `cardElevation` under the Custom theme left ~5 dp of shadow room above and below every flat card, on top of its margins. The theme pass now clears both, which tightens every card in the app.

#### Packaging
The build counter is **zero-padded to three digits** in the versionName, the APK filename and therefore the release tag (`0.5.6+012`), so builds sort in build order instead of putting `+10` before `+3`. `versionCode` keeps the unpadded integer, so upgrade ordering is unchanged; the two pre-padding names (`0.5.6+1`, `0.5.6+2`) are left exactly as they were published.

### Upstream RethinkDNS v0.5.6
Nothing new: the same base as 0.5.6+2.

## 0.5.6+2 — 2026-08-09

### 白い熊 考直

**Rebased onto the v0.5.6 release — 388 upstream commits — and, for the first time, the patched engine is built on exactly the tag’s own pin.**

#### The upstream jump
The base moves from the `v0.5.5y` tag to **`v0.5.6`** (`VERSION_CODE 67`), 388 commits later. `versionCode` becomes `30670001`+, comfortably above the previous `3063xxxx` line, so it installs as a normal upgrade rather than a downgrade. All 60 fork commits were replayed on top.

#### Upstream took half of our DoH fix — the fork keeps the other half
The idle-pool wedge we filed as [celzero/firestack#241](https://github.com/celzero/firestack/issues/241) has been **partly adopted upstream**: firestack `7ece230c` lowers the DoH connection-pool idle timeout from 3 minutes to 30 seconds, and its comment quotes our own Quad9 measurement back to us.

That is the easy half. **30 seconds sits exactly on the shortest idle window we measured** (Quad9 closes at ≤30 s), so a pooled connection can still be handed a query at the very moment the resolver drops it — and upstream added **no HTTP/2 PING health-checks**, so a half-dead connection is still discovered by losing a query rather than by a ping. The fork therefore keeps its full patch on top: a **10-second** pool plus `ReadIdleTimeout`/`PingTimeout` PING eviction.

The upside of the rebase: the patched AAR is now built on **`61894b7f` — precisely the engine `v0.5.6` pins**, so for the first time the fork’s engine matches its tag exactly instead of running ahead of it.

#### The version-31 collision (and why the first build crashed)
Worth recording, because it will recur. `AppDatabase` version **31 came to mean two different schemas**: an earlier fork build stamped 31 after *its* `MIGRATION_30_31` created the Snooping panel’s `SnoopEvent` table, while upstream’s `v0.5.6` stamps 31 after *its* `MIGRATION_30_31` creates the `Sponsor` table.

Renumbering the fork’s migration to `31 → 32` was necessary but not sufficient: a database on the fork lineage is already stamped 31, so Room skips upstream’s `30 → 31` entirely, `Sponsor` is never created, and the app dies on open with `Migration didn't properly handle: Sponsor … Found: columns = { }`. `MIGRATION_31_32` now **also creates `Sponsor` idempotently**, with upstream’s exact DDL, so both lineages converge on the same schema at 32 — the same reconciliation this migration already carried for an earlier `26 → 27` collision.

#### Carried across upstream’s refactors
- **`Logger` moved** out of the default package into `com.celzero.bravedns.util`; the ten fork-owned files that imported it are repointed.
- **`isVpnDns()` was extracted** into a new `TunFlowManager`, so the Huawei/EMUI real-fallback-DNS trap moved there with it — excluded apps still resolve, in-tunnel queries are still trapped to the DoH.
- **`VpnController.braveVpnService` → `rvpn`**, reconnecting the DNS watchdog’s entry points.
- **Upstream deleted `updateVpnConnectionState()` and the log-list `debounceJob`**; the tap-an-icon uid filter keeps its immediate, no-debounce behaviour because the query already fires at once.
- **`R.color.dividerBlack` is gone** (dividers moved onto Material 3 `?attr/colorSurfaceVariant`), so the configurable row divider now draws from the fork’s own colour and cannot be removed by a future rebase. The firewall row also became a card, so the divider is re-pinned to its bottom edge.
- **`ProxyManager.updateApp`** gained an upstream recovery path for a lost base row, which is kept — on top of the fork’s own hardening, which reads the database rather than the possibly stale in-memory cache and refuses to let a mapping conflict crash the refresh loop.
- **The rebrand sweep was re-run** over upstream’s new strings: 1829 replacements across 38 locales and 49 locale `app_name` overrides dropped, while upstream’s credit, the rethinkdns.com links and the resolver names (RDNS, RDNS Plus) stay untouched.

### Upstream RethinkDNS v0.5.6
This release is the first of ours on `v0.5.6`. Upstream's notes for it:

#### 🗺️ Lok

- *Fix*: Crash on app start-up with DNS53 in proxy mode.
- *Fix*: Re-enforce *trust/allowed* IP rules for *Isolate*d apps.
- *Improvement*: Faster WireGuard start-up when in *Proxy Lockdown* mode.
- *Improvement*: Support Android 17.
- *Improvement*: Several features graduate out of "experimental" status in *Configure -> Network*: Choose IP version, Do not route Private IPs, Use all available networks, Bandwidth Booster.
- *Improvement*: *Configure -> DNS -> Show website icons* is no longer "experimental".
- *Improvement*: Avoid showing deleted WireGuard configurations in the UI.

*Note*: This is a fast-follow release, the last major release was [`v055v`](https://github.com/celzero/rethink-app/releases/tag/v0.5.5v).

## 0.5.5y+13 — 2026-07-28

### 白い熊 考直

**The backup contract grows a “starts ticked” answer and a real cancel — a stopped export now stops, and leaves nothing behind.**

#### `LIST_CATEGORIES` states its own defaults
The 保存復元 contract gained an optional **fourth field** on each category line, saying whether that item **starts ticked** in the caller's picker — the app's decision to state, not the picker's to guess. Every line now reads `id⇥label⇥⇥on|off`: an **empty parent field** (this app's categories are flat) followed by the flag, which is positional and optional, so nothing already written breaks.

- **Nothing is marked `off`.** The rule is for things that are large, derived *and* re-creatable — downloaded tiles, a regenerable thumbnail cache — and this app exports none of that: rules, keys, endpoints and tags are all small and irreplaceable. Every line goes out as `on`, which is still worth sending: it is the app stating a default rather than the picker assuming one, and any category added later inherits a field that is already there.
- An **absent `items` extra** now resolves through a new `Cat.defaults()` — the `on` set — instead of “everything”. Identical today, and correct by construction the day a category ships `off`.
- **The in-app Export/Import sheet seeds from the same flag**, checkboxes and select-all alike, so the panel you use by hand and the automation picker start from one statement of intent.

#### `CANCEL_EXPORT` — stopping a backup actually stops it
Added to the contract after a cancelled export elsewhere in the fleet ran to completion anyway and delivered a backup that had been called off. 自由作業盤's 中止 button used to only stop *listening*; it now fires a real cancel at the app, declared as a third action on the same exported receiver.

- **Fire-and-forget.** The cancel never replies — not `OK:`, not an error, not even on a bad token — and it is a **silent no-op** when nothing is running, or when its optional `reply_id` names a run that already ended. Safe to send at any time.
- **It unwinds at a category boundary**, never mid-`write()`, never by interrupting a thread or killing the process: the export core polls the caller's cancel signal between zip entries only.
- **The half-written archive is deleted**, on both the absolute-path and SAF branches, in the same `finally` that now covers *every* failure — so a crashed export no longer leaves a short ZIP behind either. A cancelled export leaves the backup directory exactly as it found it, with nothing that could be mistaken for a finished backup.
- **`ERROR:cancelled` goes out as the original request's terminal reply**, through the same one-shot guard that carries a success, so the two can never both fire. It is sent even if nobody is still listening — it is what proves the run ended rather than continuing unseen.
- **A second concurrent export is refused** (`ERROR:export already running`), which is what makes a cancel with no `reply_id` unambiguous. The run state is static — every broadcast gets a fresh receiver instance, so the cancel arrives on a different one than the export it stops — and lock-guarded, so a cancel racing a run's own teardown cannot leave a stale flag armed for the next export.

Nothing else moved: no new categories, no renamed ids, no change to `EXPORT_STATE`, the token, or the reply machinery. This app's export path has no foreground service or wakelock to unwind — the broadcast is held open with `goAsync()` and released on every path already.

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+12 — 2026-07-28

### 白い熊 考直

**The “Apps” card opens from its own title, and re-opening the app lands you back on the screen you left.**

#### The Apps card is one target again
The Apps card's title is a full-width `TextView` layered over the card, and it carried its own click listener into a handler whose else-branch does nothing — so tapping the word **Apps**, its icon, or anywhere on that line silently swallowed the tap, and only the stats area below it opened the app list. The title now opens the app list too; the whole card behaves as a single target.

#### Re-opening from the launcher returns to where you were
Leaving the app from, say, the Apps list and tapping the icon again always dropped you back on the home screen. The launcher entry — the app-lock gate, or the home screen itself when the app-lock alias is off — is `launchMode="singleTask"`, so a launcher tap runs `performClearTop` and finishes every activity above the task root; stock reinforces that with `android:finishOnTaskLaunch="true"` on nearly every sub-activity.

Relaxing the launch mode would have fixed it and also let re-entry **skip the biometric app-lock gate**, so the fork keeps the gate and rebuilds the destination behind it instead:

- **The screen you are on is recorded** as you use it, from `BaseActivity.onResume` — the fork's app-wide chokepoint — and re-launched on top of the home screen once the home screen is reached from a plain launcher tap (`ACTION_MAIN` through the lock gate, or `CATEGORY_LAUNCHER` directly). Both `onCreate` and `onNewIntent` attempt it, because the gate's `CLEAR_TOP` hand-off can recycle a live home screen instead of creating one. The lock still runs first — you authenticate, *then* land where you left.
- **Entry points are never restored** — home, app-lock, welcome, pause, the notification handler, bubbles, checkout — and landing on one clears the memory: sitting on the home screen *is* “nothing to restore”. Only this app's own activities are ever re-opened.
- **The record is one-shot**, consumed on restore and re-recorded when the restored screen resumes, so a restore that fails can never trap you in a loop. Back from the restored screen returns to the home screen as usual.
- Restores carry `FLAG_ACTIVITY_NO_ANIMATION` so the hand-off doesn't flicker, and only primitive/String extras survive the intent round-trip — data URIs are dropped deliberately, since the read permission behind them would not survive it either.

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+11 — 2026-07-27

### 白い熊 考直

**The app id on every firewall row — visible, searchable, and sizable; and no more false “DNS wedged” alert after an update.**

#### Firewall → Apps: the package id on the row
- **Every row's label line now reads `App Name  package.id`** — the name bolded, the package id trailing it. The app list's search box *already* matched the package name (the query is `appName like … or uid like … or packageName like …`), so the id was a searchable key that was never shown; printing it also tells apart the several apps that ship under an identical display name (two “32 secs”, and so on). The search hint now reads “Search apps by uid, name, id” to say so.
- Synthetic `no_package_<uid>` rows — uids with no real package behind them — print no id.

#### …and it is fully stylable
- **A new “App id (package name)” group** on the 白い熊 考直 UI page, sitting with the app-name groups under *Firewall list*: colour, font family, weight, italic, and **size** — the same five controls every other row element has.
- **Unset, the id tracks the app name**: its size is a fraction of the name's, and its colour is a dimmed copy of the name's — so it follows the per-type user/system name colours by itself, without a second setting to keep in sync. Set any field and your value wins outright.
- **The app name got its lead back.** Stock's layout gives the name `extra_large` 16 sp against the row's 12 sp status and traffic lines; the Custom theme had been flattening it to the plain global font size. An unset name size now falls back to the global size scaled up, so the name reads as the row's headline again — and both name and id came out larger than before as a result.
- **The name's bold is a default, not an override.** Configure a weight for the app name (per-element or global) and that weight is used verbatim; otherwise the name is bolded so it separates from the id. Without this the new weight slider would have been dead for that element.
- Composition lives in one place, `CustomUi.applyFirewallLabel`, and runs after the row's theme pass, since the fallbacks read the label's *final* size and colour. The proxy-key marker folded into it — setting the label text would otherwise have wiped the appended key.

#### DNS watchdog: startup is not a wedge
Opening the app right after an update reliably raised a **“DNS wedged — tunnel restarted”** notification, with nothing wedged at all. Every tunnel bring-up opens with a burst of DNS failures — the `VpnService` was just torn down, every app on the device retries at once, and the engine is still dialling its first DoH connection — and that burst cleared the failure threshold on its own. Two gates now stand in front of a diagnosis:

- **A warm-up window** after a tunnel comes up, during which failures are dropped outright, so they cannot count later either. It is armed from both bring-up paths — a freshly created adapter and the watchdog's own recycle.
- **At least one upstream resolution since that tunnel came up.** A wedge is by definition “DNS worked, then it stopped”; with nothing ever resolved, the cause is a dead network or a bad config, which a tunnel recycle would not cure anyway.

If the arming hook somehow never fires, the watchdog arms itself off the first DNS transaction it sees — it can never go permanently silent. Genuine wedges still trigger exactly as before, just not during a tunnel's first minutes.

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+8 — 2026-07-25

### 白い熊 考直

**Headless backup automation — 考直 joins the fleet-wide 保存復元 backup run.**

The app now implements the sister-app **state-export automation contract**, so one external automation task can back up every app on the phone in a single run, this one included, and collect a per-app ✓/✗ summary with individual sizes.

#### The wire contract
- **Two new exported actions**, `shiroikuma.kojiki.action.EXPORT_STATE` and `…LIST_CATEGORIES`, handled by a new `StateExportReceiver`. `EXPORT_STATE` runs the existing category-ZIP export **headlessly** — no Activity, no interaction; `LIST_CATEGORIES` returns the exportable categories so a caller can render its own picker. Both action strings derive from `BuildConfig.APPLICATION_ID`, so they can never drift from the manifest's `${applicationId}` intent filters.
- **Extras** (all String, per the family contract): `token`, optional `path` (an absolute directory that overrides the app's own configured export directory), optional `items` (comma-separated category ids; absent = everything), optional `progress_action`, plus the reply trio `reply_action` / `reply_package` / `reply_id`.
- **Replies are a fresh broadcast** to the caller's package with `reply_id` echoed verbatim and `result` = `OK:<path>|<bytes>|<human size>|<n> categories`, `OK:` + the `id⇥label` lines, or `ERROR:<reason>` — exactly one terminal reply, guarded so an async success and a synchronous error can never both fire. No `ResultReceiver` / `PendingIntent` / `Messenger` and no reliance on the ordered-broadcast result: EMUI severs both between third-party apps, and `FLAG_INCLUDE_STOPPED_PACKAGES` is what lets a backgrounded caller hear the answer at all.
- **Distinct failures**, because they debug differently: `ERROR:automation disabled`, `ERROR:bad token`, `ERROR:no-directory`, `ERROR:no-storage-access`, `ERROR:unknown category in items: …`.
- **Progress in real counts, never a percentage** — while exporting, plain broadcasts carry a numbers-first display line (`区分 3/10 — Snoop tags`) plus structured `current` / `total` / `unit`, throttled to at most one per 500 ms with the final one always sent.

#### Storage
`path` → the configured SAF export directory → `ERROR:no-directory`. Writing to a caller-supplied absolute directory needs Android's **All-Files-Access**, so the app now declares `MANAGE_EXTERNAL_STORAGE` and asks for it with a dialog the first time the automation switch is turned on. Without the grant nothing breaks: the export falls back to the configured export directory, or replies `ERROR:no-storage-access` when there is none.

#### Token & switch
- **Reuses the app's existing automation token** (the same secret `SET_APP_RULE` / `SET_WG_STATE` already use) rather than adding a second one. Newly generated tokens are 24 `SecureRandom` bytes, hex-encoded.
- **Constant-time comparison** (`MessageDigest.isEqual`) now guards *all three* automation receivers, replacing the plain `!=` check.
- **A new master switch, default OFF** — nothing is reachable until it is turned on. Both the switch and the token are excluded from the export, so neither ever travels inside a backup ZIP.

#### UI
Two rows inside the existing **Export / Import** section of the 白い熊 考直 UI page, directly below the Export / Import entry — deliberately not a section of its own, because a backup feature belongs where backup lives, in the same place in every sister app:
1. the **master switch**, with a one-line description (and, while All-Files-Access is missing, a tappable warning row that opens the system grant screen);
2. the **token row**, showing the secret abbreviated, copying it in full on tap, with **Regenerate** on the right behind a warning that pasted copies stop working.

#### Backup file naming (breaking, deliberate)
Every backup this app writes — from the automation path **and** from the Export/Import panel — is now named:

```
shiroikuma-kojiki_<yyyy-MM-dd_HH-mm-ss>.zip
```

No version, no `-export` infix, no suffixes. 白い熊 keeps every app's backups in one folder, so they must sort and read uniformly across apps. The previous prefix is still recognised by the panel's "last export" line, so older backups stay visible; and it remains **one ZIP per export, always** — every category is an entry inside the single archive.

#### Internals
`KojikiExport.export()` gained an `onProgress` callback and now writes categories in declaration order (so progress reads identically every run), and the export-directory helpers moved into `KojikiExport`. The panel and the receiver are therefore two thin callers of one export core, sharing one directory and one naming rule — no export logic is duplicated, and a headlessly-produced ZIP is a perfectly ordinary backup the panel can import.

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+7 — 2026-07-24

### 白い熊 考直

**Export/Import moved onto the UI page; the UI page restyled after the kxkb Keyboard UI; ArcaneChat-style dialog buttons.**

- **Export/Import relocated** from Settings (the old Backup & Restore position) to the **top of the 白い熊 考直 UI page**, as its own section: a bold underlined heading with a name + description row beneath it that opens the category sheet. The Settings row and its divider are gone.
- **kxkb-style page look** for the whole 白い熊 考直 UI page, matching the 白い熊 kxkb fork's Keyboard UI: section headers are 20 sp bold accent with a 2 dp underline exactly as wide as the title text; subgroup labels are 16 sp medium with a short 1.5 dp text-wide underline; sections are separated by thin neutral edge-to-edge hairlines. (Previously every underline stretched the full page width — a `MATCH_PARENT` rule inflating its wrap-content box — and headers were lighter-weight.)
- **Export/Import sheet action row** restyled ArcaneChat-style: fully-rounded **pill** outline buttons sized to their text, a new **Cancel** pill alone on the left (the sheet previously had no cancel button), and **Import + Export** grouped on the right (previously two half-width rectangles).

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+3 — 2026-07-21

### 白い熊 考直

**Complete 白い熊 考直 rebrand across all user-visible text.**

Every user-visible "Rethink" / "RethinkDNS" mention now reads **白い熊 考直** — triggered by the new-app-installed notification still announcing "Rethink blocked recently installed app".

- **All locales, all strings** (42 `values*/strings.xml` files, 1794 replacements): new-app single + bulk notifications, low-memory and accessibility notifications, the biometric "Unlock" prompt, VPN / always-on / lockdown dialogs, onboarding slides, settings descriptions, and notification-channel descriptions. Replacements are case-sensitive, so URLs (`rethinkdns.com`, `rethink-app`) and resource ids stay untouched.
- **49 locale `app_name` overrides dropped** — some locales still forced "rethink" or a translated app name; the untranslatable 白い熊 考直 defaults now apply everywhere.
- **66 transliterated brand names replaced** in locale prose (Hindi रीथिंक, Urdu ریتھینک, Tamil மறுபரிசீலனை, Arabic إعادة التفكير, …).
- A hardcoded brand string in `activity_checkout_proxy.xml` rebranded.

Deliberately kept: the About screen's upstream credit (under "白い熊 考直 is based on Rethink."), the contributors list, resolver/service names that name the external resolver (RDNS, RDNS Plus, "RethinkDNS Basic"), and all internal identifiers (intent keys, DB tables, log tags, the pcap folder).

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+2 — 2026-07-17

### 白い熊 考直

**Real fallback DNS so OS-excluded apps resolve on Huawei/EMUI.**

On Huawei/EMUI, an app set to **Exclude** (Android's OS-level VPN bypass) has its DNS misrouted by the platform to the VPN's advertised DNS servers. The fork only advertised the fake in-tunnel DNS IP (`10.111.222.3`), which an excluded app can't reach (it bypasses the tunnel) — so every lookup failed. Symptom: an excluded app (e.g. Jami) intermittently "not sending", with Huawei's per-app DNS-failure counter climbing live and the OEM's dns-cure/wifipro remediation then strangling connectivity. (Keeping the app in-tunnel via *Bypass Universal* fixed DNS but made firestack's DNS-ALG churn on the app's raw-IPv6 P2P traffic — ~82% CPU — so Exclude + this fix is the right answer for a P2P app.)

The fork now advertises a **real fallback resolver** (Quad9 `9.9.9.9` / `2620:fe::fe`, matching the usual DoH) as a secondary VPN DNS alongside the fake IP. It's trapped identically to the fake IP at every site (`addDnsServer4/6`, `addDnsRoute4/6`, `isVpnDns`, `getFakeDns`), so **in-tunnel apps' queries to it are still captured and answered via the DoH — no leak** — while an excluded app reaches the real resolver directly and resolves.

Validated on-device (Jami back on Exclude): kojiki dropped from 82% to idle with zero engine churn for the app; Jami's Huawei DNS-failure counter froze and Jami works; and no DNS leak — every in-tunnel domain resolved to a synthetic `100.64.0.0/10` ALG IP (the DoH path) with zero `9.9.9.9:53` egress.

### Upstream RethinkDNS v0.5.5y
Nothing new: the same base as 0.5.5y+1.

## 0.5.5y+1 — 2026-07-17

### 白い熊 考直

Rebased the entire fork onto the upstream **`v0.5.5y`** release tag (`VERSION_CODE 63`; 135 commits past `v0.5.5x`). All fork features carried over; the DoH idle-pool self-healing (watchdog + patched engine, see `0.5.5x+14`) is preserved on the new engine.

#### Rebase adaptations
- **Patched engine on the new pin:** the DoH idle-pool fix (`IdleConnTimeout` 3m→10s + HTTP/2 PING health-checks) was cherry-picked onto firestack `310d7bc603` (the v0.5.5y pin) and rebuilt from source; wired via `firestackRepo=local`. The engine still exhibited the stock idle-pool bug, so the patch remains necessary.
- **Honest WireGuard status:** migrated to firestack’s Int proxy-status ids (upstream changed them from Long in v0.5.5y).
- **WireGuard restore-verify:** ported to v0.5.5y’s plaintext-config storage (reads back + parses each restored tunnel, dropping unreadable phantoms).
- **Startup crash-loop fix (uid collisions):** upstream now dedupes conflicting proxy-app-mapping rows transactionally, so the fork workaround was reduced to its two surviving improvements — read live DB rows (not the stale cache) and never let a mapping error crash the refresh loop.
- Retired `BackupRestoreBottomSheet` stays removed; upstream’s new `BASE_VERSION_CODE` build field is fed the fork version code.

### Upstream RethinkDNS v0.5.5y
This release is the first of ours on `v0.5.5y`. Upstream's notes for it:

#### 💤 Zzzzz 4

- *New*: Notifications for unsuspecting users on Rethink's own traffic being blocked when in *Loopback* mode.
- *New*: Rethink's own traffic logs unified with *Configure -> Logs -> Network*, like it was for DNS.
- *Improvement*: Handle database failures more gracefully to avoid near-constant, crashes on app startup.
- *Improvement*: WiFi/Mobile automation for WireGuard and RPN under certain scenarios.
- *Improvement*: A few quality of life improvements on backup and restore for WireGuard configurations.
- *Improvement*: Tuning down aggressiveness of "Block when DNS is bypassed" rule.
- *Improvement*: A bit more eager WireGuard reconnectivity attempts on recovering from network loss events.
- *UI*: Close all active connections button in *Stats*.
- *UI*: Show server (endpoint) information for all active RPN locations.
- *UI*: Show exit IP geo-location for third-party WireGuards when *Configure -> Settings -> Show provider information* is turned on.
- *Fix*: Avoid "Endpoint-Independent Mapping" to-be looped-back (UDP) traffic when in *Loopback* mode.
- *Fix*: Avoid looping back *System DNS* when in *Loopback* mode.
- *Fix*: "Transport ended" failures  when switching between DNSCrypt servers.
- *Fix*: In cases where Rethink itself is proxied when in *Loopback* mode, avoid looping back WireGuard traffic more than once.
- *Fix*: Incorrect application of IP/Port firewall rules during DNS resolution time.

*Note*: This is a fast-follow release, the last major release was [v055v](https://github.com/celzero/rethink-app/releases/tag/v0.5.5v).

## 0.5.5x+14 — 2026-07-17

### 白い熊 考直

#### Self-healing DNS — root cause, engine patch, watchdog

**The problem (diagnosed 2026-07-17, mechanism-proven):** stock firestack pools DoH connections for 3 minutes (`IdleConnTimeout`) with no HTTP/2 keep-alive health-check, while resolvers close idle DoH connections far sooner — measured from the same network: **Quad9 ≤ 30 s, Mullvad ≤ 90 s, Cloudflare > 240 s**. Every DNS lull beyond the resolver’s window left only dead connections in the pool; the next queries were written into them, hung ~10 s, and died as `unexpected EOF` / `http-status: 502` bursts — every few minutes, all day. Downstream, ALG mappings expired (killing established flows of *allowed* apps) and the OS’s own connectivity probes failed through the tunnel, flapping Android’s network validation device-wide — even VPN-*excluded* apps lost connectivity.

**Patched engine** (firestack branch `kojiki-doh-idle` on the `fd3dbcd769` pin):
- `IdleConnTimeout` 3 m → **10 s** — pooled connections never outlive any resolver’s idle window, so the corpse-pool state is structurally impossible on every resolver.
- `http2.ConfigureTransports` with `ReadIdleTimeout = 10 s` / `PingTimeout = 5 s` — half-dead HTTP/2 connections are detected by PING and evicted instead of eating a query.
- Wired via `firestackRepo=local` in `gradle.properties` (flatDir `app/libs/tun2socks.aar`, gitignored); one property flips back to the stock Maven engine.

**DNS watchdog** (`KojikiDnsWatchdog`, fed every DNS transaction):
- Rate-based detection: ≥ 8 upstream failures within a 3-minute sliding window (no consecutive-streak and no cached-flag gating — the wedge is bursty/partial, and the engine’s cacher stamps `cached=true` even on failures).
- First trigger: a **full Go-tunnel recycle** (a real `restartTunnel` with seamless fd hand-off — a plain link update keeps wedged Go transports and dead ICMP netstack endpoints alive), clearing wedged DoH transports and the `endpoint is in invalid state` ICMP wedge.
- Re-trigger within 15 minutes of a restart (with recent successes on record): **automatic failover to Google DoH** plus another recycle. 5-minute action cooldown; every action posts a notification.
- Watchdog telemetry bypasses the level-gated in-app logger (raw logcat lines, tag `KojikiDnsWatchdog`).

**Validation** (on-device, 33 min of worst-case idle-then-burst traffic on Quad9 — the resolver that wedged constantly on stock): **zero** corpse-pool failures; 50 server-side idle kills absorbed by the health-check before any query rode them; one rare HTTP/2 stream-reset incident self-healed by the watchdog in under a second. Quad9 is viable again as a privacy-first primary.

### Upstream RethinkDNS v0.5.5x
Nothing new: the same base as 0.5.5x+5.

## 0.5.5x+5 — 2026-07-09

### 白い熊 考直

#### Major features

**Snooping panel — on-device DNS snoop detection**
- A new panel that classifies every DNS query on-device into three tiers of snooping (against the local blocklists) and shows which apps talk to trackers/telemetry, with one-tap blocking of a snooping domain.
- Per-domain **tags/categories**: create, assign, and manage your own labels for snoop domains; tags are included in Export/Import.
- Sorting and filtering (default newest-first), tap an app icon to filter the panel to that app, long-press the icon to open the app.
- Detection is **decoupled from DNS logging**: the classifier runs ahead of the logs-enabled gate, so switching query logging off no longer silences the panel.

**白い熊 考直 UI — configurable theme + global font**
- A new “Custom” app theme, now the **default**, with a “Customize → 白い熊 考直 UI” settings page.
- Full-ARGB colour pickers for background, accent, and text; a global font with configurable family, weight, and size, applied app-wide at runtime.
- Dialogs, bottom sheets, toasts, the home start button, filter chips, FABs, and toggle groups are all themed; accent-on-accent contrast is resolved per-widget (luminance-picked on-colours).
- Ships seeded with the black `#000000` / pure-yellow `#FFFF00` look; pure yellow is used everywhere (the material `#FFEB3B` was purged).
- Black/yellow launcher icon (yellow shield on black, enlarged foreground).

**Export / Import — replaces stock backup/restore**
- Category-based export/import (a ZIP of per-category JSON + font files); the Settings “Backup & Restore” row now opens it.
- Ten categories, each individually selectable: app settings · appearance + fonts · snoop tags · per-app firewall rules · custom domain rules · custom IP rules · WireGuard tunnels + per-app bindings · blocklist selection · DNS custom endpoints (DoH / DoT / DNSCrypt / DNS proxy / ODoH) · proxies (SOCKS5 / HTTP).
- Portable by construction: per-app firewall rules and WireGuard bindings key on **package name**, not uid; rules for apps not yet installed park in a pending store and apply automatically when the app is installed.
- Import correctness: the selected DNS endpoint is actually re-selected; WireGuard import replaces all mappings and re-applies per-app bindings and lockdown so they genuinely stick; imports are future-proof (unknown fields skipped, missing fields take entity defaults, rows upsert).
- Blocklist category exports the **selection + a portable stamp** (list metadata, not the ~100 MB data files), with a pre-restore guard when the on-device blocklist is not downloaded.

**Honest WireGuard status**
- A tunnel with traffic flowing is no longer read as “Failing”: status is derived from actual tunnel behaviour on the one-WG list, the multi-WG list, the config detail screen, **and the home-screen Proxy card**.

**Automation intents**
- `SetAppRuleReceiver`: an external broadcast sets a per-app firewall rule (bypass / exclude / isolate / none, wifi/data granularity), gated by a settings token.
- `SetWgStateReceiver`: an external broadcast enables or disables a named WireGuard tunnel, same token gate.

#### WireGuard
- Per-tunnel **export** button on the config detail screen: writes a standard wg-quick `.conf` (after a plaintext-key warning) via SAF, re-importable anywhere — WireGuard configs become portable across installs and keystores.
- Hardened restore: after re-encryption the config is read back and verified; a failed verify is logged and the phantom DB row removed.

#### Log tabs
- Tap a log row’s app icon to filter the tab by that app; long-press opens the app.
- Blocked/allowed visibility on log rows plus full density/divider theming under the Custom theme.

#### Fixes
- **Startup crash loop**: a stale old-uid row alongside a current-uid row in the WG proxy-app mapping table crashed every launch (`UNIQUE constraint failed` in the startup refresh). The uid update now dedupes from the real DB rows first and can no longer crash the refresh loop; the fix self-heals the corrupt rows on first launch.
- **Blocklist download OOM**: upstream’s ray-id interceptor buffered the whole response body in memory, aborting large blocklist downloads; it now peeks a bounded prefix.
- Readable no-dim dialogs under the Custom theme; app icons are no longer tinted away.
- Honest fork versioning: `versionName` encodes commits-ahead-of-tag when tracking past a release (`<version>-<ahead>+<build>`, the `-<ahead>` dropped at `0`).

#### Packaging & fork plumbing
- App id `shiroikuma.kojiki` (installs side-by-side with stock; the code namespace stays `com.celzero.bravedns`), launcher label **白い熊 考直**, page headers and the About screen rebranded with attribution to RethinkDNS.
- Tracks upstream’s **released tags** (currently `v0.5.5x`) with the tag’s pinned firestack engine — deliberately not `main`, whose reworked wgproxy engine regressed idle WireGuard relays.
- `buildFoss` Gradle task: assembles the signed, de-Googled `fdroidFullRelease`, copies the arm64-v8a APK to `~/tmp/`, auto-increments the build number; the F-Droid build gate is extended to cover it (Firebase plugins skipped, a dangling Firebase import removed).
- Fork versioning: `versionCode = <upstream code> * 10000 + <build>` with upstream’s per-ABI offset, so every fork build upgrades cleanly over the previous line.
- Upstream `FUNDING.yml` removed (the fork does not inherit funding links).

### Upstream RethinkDNS v0.5.5x
This release is the first of ours on `v0.5.5x`. Upstream's notes for it:

#### 💤 Zzzzz 3

- _Improvement_: Global / user-preferred DNS (set in *Configure -> DNS -> Type*) works alongside *Simple*-mode WireGuard, regardless of *Configure -> DNS -> Split DNS* setting.
- _Improvement_: Prompt exemption for Rethink when *Configure -> Network -> Loopback* is turned on.
- _Improvement_: Intermittent failures when restoring backed-up WireGuard configs.
- _Fix_: Both WiFi-only & Mobile-only *automation* can be turned on for *Advanced*-mode WireGuard & RPN.
- _Fix_: Unresponsive *Configure -> DNS -> On-device blocklists* UI.

*Note*: This is a fast-follow release, the last major release was [v055v](https://github.com/celzero/rethink-app/releases/tag/v0.5.5v).
