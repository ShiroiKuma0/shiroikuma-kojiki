# Per-app firewall rules — what is special, and why

白い熊 考直 · knowledge base, started 2026-12-14. One place to see **which apps have an unusual
rule and the reason**, so the decision is not lost and is not made twice. Where a reason was never
written down, the table says so — it is a question, not a fact.

Related: `CLAUDE.md` (Features 7, 11, 19, 30, 33, 45), `CHANGELOG-shiroikuma.md`. The rule set a
fresh install receives is `customui/KojikiBaseSet.kt` (Feature 30).

## 1. The rules, and what each costs

| Rule | Where the app's traffic goes | Universal rules | Seen by kojiki | Privacy cost |
| --- | --- | --- | --- | --- |
| *none* | into the tunnel, through Global WireGuard | apply | logged, blocklisted, rule-able | none |
| **Bypass Universal** | the same | waived (not in use, locked, unknown source, DNS bypass, port 80 …) | logged, blocklisted, per-app IP/domain rules apply | none |
| **Bypass DNS & Firewall** | the same | waived, and its DNS skips the blocklist | logged | its lookups are not filtered |
| **Isolate** | the same | block everything except trusted IPs | logged | none |
| **Exclude** | **outside the tunnel**: real IP, the system resolver (plain DNS), **beside** Global WireGuard | not applicable | **nothing** — no log, no rule, no blocklist | the operator sees every destination; peers see the real IP; it keeps working while Global WireGuard is blocked |

Things that are easy to get wrong:

- **Rules are per uid.** Every package of a shared uid moves together (uid 1000 holds about 25
  system packages). A tap on one is a decision about all of them; the UI asks first.
- Choosing a bypass, Exclude or Isolate stores the row's own Wi-Fi/data toggles as *allowed*
  (`ConnectionStatus.ALLOW`). A block stored next to a bypass would still win.
- An Isolate row's toggles are drawn in upstream's grey, not lit.
- The tunnel leaves the private ranges (10/8, 172.16/12, 192.168/16) out and pins the WireGuard
  overlay back in (Feature 7), so **plain LAN traffic never needs Exclude**.
- Kojiki's own traffic bypasses its tunnel by design (uid of the app itself).

## 2. The decision rule

1. **Default for a system or background-connection app: Bypass Universal.** It keeps the app in the
   tunnel, visible and filterable, and still lets it hold a connection while idle.
2. **Exclude only for a recorded reason** — a concrete fault that only Exclude cured, or an app
   that provably speaks only to local addresses. Write the reason in the table below **and** as the
   app's note in the apps view (notes are exported).
3. Never Exclude `android` / the network stack / the phone uid: the system's own DNS and
   connectivity handling depend on the tunnel (they are Bypass Universal in the base set).
4. After a rule change, diff a fresh export against the baseline before guessing what broke.

## 3. The special apps

Status: **decided** = 白い熊 decided it · **base set** = shipped by `KojikiBaseSet` with the reason
given there · **open** = not decided · **no reason recorded** = the rule exists, its cause is lost.

| App (package, uid at 2026-12-14) | Rule | Why | Status |
| --- | --- | --- | --- |
| 白い熊 魔法絨毯 (`shiroikuma.mahojutan`, 10018) | **Exclude** | Encrypted file transfer between devices over the LAN or a Wi-Fi Direct hotspot. It speaks only to private addresses (TCP/UDP 3290 and 3291, a multicast group, the hotspot gateway) and has **no internet connection and no DNS**, so Exclude leaks nothing. Its classic route pins the whole process to the real Wi-Fi network with `bindProcessToNetwork`; the paired route uses plain sockets with unbound listeners that need inbound packets on the real interface. It was only ever verified Excluded (2026-08-11); Bypass Universal is untested. Moving it gains almost nothing and risks the receiving path. Lockdown is off on this phone, so a refused bind is not expected. Answer read from its code by its own chat, nothing run. **If ever tested:** with the tunnel up and the app on Bypass Universal, send a file **from the PC to the phone** over the paired route, phone screen on; the PC never listing the phone, or failing to reach it, means back to Exclude. A hotspot test (phone joins the PC's hotspot and sends) would show a refused bind as a 30 s timeout. | **decided 2026-12-14: stays Exclude** |
| 白い熊 Jami (`shiroikuma.jami`, 10210) | Exclude | The base set (+055) replaced a hand-set Bypass Universal with Exclude; **the reason is not written down** (probably fast, uninterrupted connections). Exclude puts its DHT and call traffic outside Global WireGuard: the operator sees it, call peers see the real IP, its DNS is plain. Its gain is surviving VPN restarts (a long-lived socket over the old tun is aborted by a restart, Feature 24). Bypass Universal would put it behind the profile at the cost of a reconnect on a restart and possibly more TURN relaying in calls (unmeasured). | **open** — test a call on Bypass Universal |
| Huawei and Google services with their own uid: HMS Core `com.huawei.hwid` (10100), Huawei location `com.huawei.lbs` (10106), Huawei Cloud `com.huawei.hicloud` (10097), Huawei Services Framework `com.huawei.android.hsf` (10049), Play services `com.google.android.gms` (10260), Play Store `com.android.vending` (10259) | Exclude on the phone; **Bypass Universal in the base set** | The base set lists them as Bypass Universal; the phone differs (set by hand, reason lost). They send device and location identifiers; Exclude hides that from kojiki. The old EMUI trap (excluded apps handed the VPN's fake DNS address) was fixed in 0.5.5y+2 and no longer applies. Open: whether HMS push or location behave from an IVPN exit address. | **open** — move to Bypass Universal, check push, location, Huawei Cloud for a day |
| uid 1000 system group (`android`, `com.android.settings`, the network-stack variants, telecom, keychain, `com.huawei.*` system parts … ≈25 packages) | Exclude on the phone; **Bypass Universal in the base set** (`android`, the network stack) | One uid, one rule. The base set puts `android` and the network stack on Bypass Universal because the system's DNS and connectivity handling depend on the tunnel. | **open** — second batch, after the services above are stable |
| Network stack (uid 1073 or inside 1000), phone `com.android.phone` (1001), media server (`no_package_1013`), GPS (`no_package_1021`, `com.qualcomm.location`), download manager, captive-portal login, Intune Company Portal | **Bypass Universal** (base set) | Parts a phone needs once everything is blocked. Never Exclude. | **base set** |
| Termux `com.termux`, 白い熊 自由作業盤 `shiroikuma.jiyusagyoban`, 白い熊 応用管理 `shiroikuma.oyokanri` | **Bypass Universal** (base set) | They hold a connection in the background, so "app not in use" must not cut them: after the update to +054 a Slave's ssh tunnel stayed cut for three hours; 応用管理's VirusTotal lookup was refused while it was on screen. Termux is also bound to the SSH-hub profile with Lockdown. | **base set** |
| Android Auto (`com.google.android.projection.gearhead`), KDE Connect (`org.kde.kdeconnect_tp`, 10348), 白い熊 輪電話 (`shiroikuma.rindenwa`, 10249), 白い熊 ArcaneChat (`shiroikuma.arcanechat`, 10204) | Exclude (parked in the base set until installed) | Agreed with 白い熊 from the exports; **the individual reasons are not recorded.** Hypotheses: Android Auto talks to the car over a local link; KDE Connect to the local network; 輪電話 is a phone line (SIP). | **no reason recorded** — test each in the tunnel before moving |
| `com.beeper.android` (10179), `shiroikuma.shutokukanri` (10215), `shiroikuma.kuruma` (10392) | Exclude on the phone | **No reason recorded.** | **no reason recorded** |
| 白い熊 考直 itself (`shiroikuma.kojiki`, 10212) | outside the tunnel by design | Its own traffic (DoH, WireGuard) cannot go through the tunnel it builds. Not a rule, not a choice. | **by design** |
| Bypass DNS & Firewall: `com.bubblesoft.android.bubbleupnp` (+ unlocker), 白い熊 FairEmail, `me.webalert`, `org.zwanoo.android.speedtest`, `cz.anytime.mobile.android`, `org.softeg.slartus.forpdaplus`, 白い熊 書類管理, `no_package_1021` | Bypass DNS & Firewall | In the 2026-12-14 export. Reasons not recorded; BubbleUPnP (local media) and the Speedtest app are the obvious candidates for a local-network or measurement need. | **no reason recorded** |

## 4. How to check and how to extend

- **Which apps are really outside the tunnel:** `ip rule show` on the phone lists the uids routed
  into the tunnel's table (`from all iif lo oif tun1 uidrange A-B lookup N`); a uid in a gap is
  Excluded. `pm list packages -U` maps uids to packages. No root needed. (Over adb:
  `adb shell 'ip rule show; pm list packages -U'`.)
- **A baseline to diff against:** Export (app settings, firewall apps / domains / IPs) plus that
  snapshot. The one of 2026-12-14 is kept in the gitignored `.scratch/privacy-baseline_2026-12-14/`;
  it is private, because an export holds the whole app list. WireGuard exports hold private keys:
  keep them out of the repository altogether.
- **Adding an entry:** a package, its uid, the rule, the reason **in one concrete sentence**
  (a fault, a measurement, a read of its code), who decided and when. If the reason is a guess, say
  "hypothesis". Also write it as the app's note in the apps view.
- **Consulting an app's own chat** (the chat of its repository) is the right way to learn what it
  needs from the network; ask for sockets, interface binding and what a VPN could break, with file
  references. Mahōjūtan's entry is an example.
