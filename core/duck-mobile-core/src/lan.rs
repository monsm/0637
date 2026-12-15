//! Other ducks on the same LAN.
//!
//! The physical robot has no such feature; this is the phone's social layer.
//! Each app announces itself on UDP 8766 every two seconds, keeps the peers
//! it has heard from, and can send a greet or a small gift. A greet is
//! answered with a hello back and both ducks react with their own official
//! voices. A gift is one of the duck's own reactions too: a treat becomes the
//! ground-pick peck, an emotion becomes that official emotion.
//!
//! A chorus is the room singing together: one duck leads with one to three
//! official emotions, and every duck that hears the packet plays the same
//! moves on the same beat.
//!
//! The protocol is deliberately tiny and cannot command anything: the only
//! verbs are announce, greet, hello, pair, gift and chorus. A greeting, a
//! gift or a chorus reaches the duck as one of its own reactions, never as
//! a control input or an observation. A gift or a chorus only counts from a
//! PAIRED duck: both people typed the same six-digit code, so a stranger
//! broadcasting on the Wi-Fi is visible but cannot touch the duck.

use serde_json::{Value, json};
use std::net::{SocketAddr, UdpSocket};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

pub const PORT: u16 = 8766;
const VERSION: u64 = 1;
const ANNOUNCE_EVERY: Duration = Duration::from_secs(2);
const PEER_TTL_MS: u128 = 8_000;
/// One pair attempt per source per window: six digits are brute-forceable at
/// datagram rates, so a wrong guess costs the whole window.
const PAIR_EVERY_MS: u128 = 1_000;
const MAX_PEERS: usize = 16;
const MAX_MESSAGE: usize = 2_048;
/// One gift per peer in each direction per three seconds; a flood is one
/// gift. Public because the HTTP sender keeps the same window.
pub const GIFT_EVERY_MS: u128 = 3_000;
/// The wire's chorus rules: one to three official emotion names per song.
/// Public because the route and the apply layer check the same bounds.
pub const CHORUS_MAX_MOVES: usize = 3;
/// The lead's song when the request names no moves.
pub const CHORUS_DEFAULT_MOVES: [&str; 2] = ["laugh", "yes_fast"];
/// One chorus per sender per ten seconds on the receiving side; a second
/// packet inside the window is dropped silently, like a gift flood.
const CHORUS_EVERY_MS: u128 = 10_000;
/// The two things a duck can gift. A treat is food; an emotion is a mood by
/// its official name (`value`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum GiftKind {
    Treat,
    Emotion,
}

impl GiftKind {
    pub fn as_str(&self) -> &'static str {
        match self {
            GiftKind::Treat => "treat",
            GiftKind::Emotion => "emotion",
        }
    }
}

#[derive(Debug, Clone, PartialEq)]
pub enum PeerEvent {
    /// Somebody said hello to this duck.
    Greeted { from: String, name: String },
    /// A duck we greeted answered.
    Replied { from: String, name: String },
    /// A known peer sent a gift, addressed to us or to every duck. The
    /// emotion name is carried through unvalidated: lan.rs has no runtime
    /// and cannot know which official emotions this build loaded, so the
    /// apply layer (ffi.rs) checks the name and drops an unknown gift.
    Gift {
        from: String,
        name: String,
        gift: GiftKind,
        value: String,
    },
    /// A known peer started a chorus: every duck in the room performs the
    /// same official moves together. The id identifies one chorus across the
    /// room; moves are official emotion names, already validated at the wire.
    Chorus {
        from: String,
        name: String,
        id: String,
        moves: Vec<String>,
    },
    /// A room-wide ensemble: the lead authored a short score of official
    /// moves (and optional voice tags), addressed by role. Every duck plays
    /// ITS OWN part through its own runtime — the packet carries no pose,
    /// no joint command and no control verb.
    Ensemble {
        from: String,
        name: String,
        id: String,
        role: usize,
        roles: usize,
        moves: Vec<String>,
        sounds: Vec<String>,
    },
}

struct Peer {
    id: String,
    name: String,
    addr: SocketAddr,
    last_seen_ms: u128,
    replied: bool,
    /// Set when we greeted this duck, consumed by their hello: only a duck
    /// we actually greeted can be marked replied.
    awaiting: bool,
    /// The last greet we answered, so a flood of datagrams is one greeting.
    last_greet_ms: u128,
    /// The last gift we accepted from this duck: one per three seconds.
    last_gift_ms: u128,
    /// The last gift we sent this duck: the sender's own window.
    last_sent_gift_ms: u128,
    /// The last chorus we accepted from this duck: one per ten seconds.
    last_chorus_ms: u128,
    /// The last ensemble we joined from this duck: one per ten seconds too.
    last_ensemble_ms: u128,
    /// Both people typed the same six-digit code for this duck. Gifts and
    /// choruses are refused until it is true; a peer can still be seen and
    /// greeted, which is what "visible but not trusted" means.
    paired: bool,
}

struct Inner {
    id: String,
    name: String,
    peers: Vec<Peer>,
    events: Vec<PeerEvent>,
    /// The official emotion names this build loaded: an emotion gift for a
    /// name that is not on the list is refused at the wire, so a junk packet
    /// spends neither the window nor a place in the event queue.
    emotions: Vec<String>,
    /// The six digits this person typed; None until the pairing row is used.
    /// Both sides must have set the same code for a pair to complete.
    pair_code: Option<String>,
    /// The last pair attempt from each source, for the throttle. Bounded:
    /// an entry older than a few windows is dropped before a new one lands.
    pair_attempts: Vec<(std::net::IpAddr, u128)>,
    /// The last greet accepted from each source, for the same kind of
    /// throttle. The per-peer window alone cannot stop a host that rotates
    /// ids: every new id has no window, and each first greet creates a row
    /// and fires an emotion. One host is one greeting a second.
    greet_sources: Vec<(std::net::IpAddr, u128)>,
}

/// The shared half: the listener thread and the shell both use it.
#[derive(Clone)]
pub struct Lan {
    inner: Arc<Mutex<Inner>>,
    socket: Arc<UdpSocket>,
}

impl Lan {
    /// Bind the peer port and start announcing. Returns None when the port is
    /// taken (another duck on this device) — the rest of the duck still runs.
    pub fn start(name: &str, requested_id: Option<&str>) -> Option<Lan> {
        let socket = UdpSocket::bind(("0.0.0.0", PORT)).ok()?;
        socket.set_broadcast(true).ok()?;
        socket
            .set_read_timeout(Some(Duration::from_millis(200)))
            .ok()?;
        let inner = Arc::new(Mutex::new(Inner {
            id: stable_id(requested_id),
            name: clean_name(name),
            peers: Vec::new(),
            events: Vec::new(),
            // Empty until duck_core_load_emotions publishes the official
            // list; an emotion gift before then is simply refused.
            emotions: Vec::new(),
            pair_code: None,
            pair_attempts: Vec::new(),
            greet_sources: Vec::new(),
        }));
        let socket = Arc::new(socket);
        let listener_socket = socket.clone();
        let listener_inner = inner.clone();
        std::thread::Builder::new()
            .name("duck-lan".to_owned())
            .spawn(move || listen(listener_socket, listener_inner))
            .ok()?;
        Some(Lan { inner, socket })
    }

    /// Both people typed the same six digits. Setting a code does NOT pair
    /// anybody: the peer still has to send the same code in a `pair` packet,
    /// and this duck answers with its own. Invalid or empty codes clear it.
    pub fn set_pair_code(&self, code: &str) -> bool {
        let code = code.trim();
        let held = if valid_code(code) {
            Some(code.to_owned())
        } else {
            None
        };
        let ok = held.is_some() || code.is_empty();
        if let Ok(mut inner) = self.inner.lock() {
            inner.pair_code = held.clone();
            if !ok || code.is_empty() {
                for peer in inner.peers.iter_mut() {
                    peer.paired = false;
                }
            }
        }
        ok
    }

    /// Whether this person has set a six-digit pairing code. The UDP pad
    /// uses it as its gate: no code, no unauthenticated control channel.
    pub fn pair_code_set(&self) -> bool {
        self.inner
            .lock()
            .is_ok_and(|inner| inner.pair_code.is_some())
    }

    /// Ask one visible duck to pair. Unicast, like a gift; the answer marks
    /// both sides. An unknown peer or a duck we have no code for is refused
    /// before anything leaves the socket.
    pub fn pair(&self, target: &str) -> Result<(), String> {
        let inner = self
            .inner
            .lock()
            .map_err(|_| "the peer table is busy".to_owned())?;
        let Some(code) = inner.pair_code.clone() else {
            return Err("set a six-digit pairing code first".to_owned());
        };
        let Some(peer) = inner.peers.iter().find(|peer| peer.id == target) else {
            return Err("no such peer".to_owned());
        };
        let message = json!({
            "v": VERSION,
            "type": "pair",
            "from": inner.id,
            "name": inner.name,
            "code": code,
        });
        self.socket
            .send_to(message.to_string().as_bytes(), peer.addr)
            .map(|_| ())
            .map_err(|error| error.to_string())
    }

    pub fn set_name(&self, name: &str) {
        if let Ok(mut inner) = self.inner.lock() {
            inner.name = clean_name(name);
        }
        let _ = self.announce();
    }

    /// The official emotion names, for refusing an unknown mood at the wire.
    pub fn set_emotions(&self, names: Vec<String>) {
        if let Ok(mut inner) = self.inner.lock() {
            inner.emotions = names;
        }
    }

    /// Say hello to one peer, or to every duck when `target` is None.
    pub fn greet(&self, target: Option<&str>) {
        let (from, name, peer) = match self.inner.lock() {
            Ok(mut inner) => {
                // Mark who we asked, so their hello is the only thing that
                // can flip the replied flag.
                match target {
                    Some(id) => {
                        if let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == id) {
                            peer.awaiting = true;
                        }
                    }
                    None => {
                        for peer in inner.peers.iter_mut() {
                            peer.awaiting = true;
                        }
                    }
                }
                (
                    inner.id.clone(),
                    inner.name.clone(),
                    target.and_then(|id| {
                        inner
                            .peers
                            .iter()
                            .find(|peer| peer.id == id)
                            .map(|peer| peer.addr)
                    }),
                )
            }
            Err(_) => return,
        };
        let message = json!({
            "v": VERSION,
            "type": "greet",
            "from": from,
            "name": name,
            "to": target.unwrap_or("all"),
        });
        let bytes = message.to_string().into_bytes();
        match peer {
            Some(addr) => {
                let _ = self.socket.send_to(&bytes, addr);
            }
            None => {
                let _ = self.socket.send_to(&bytes, ("255.255.255.255", PORT));
            }
        }
    }

    /// Send one gift to a known peer: a treat, or an emotion by its official
    /// name. The packet is unicast to the address greet uses, so a gift never
    /// becomes a broadcast to ducks that were never chosen. Validation (an
    /// unknown peer) is checked before anything leaves the socket; the one
    /// per-peer window is spent only when the send succeeds. `claim` says the
    /// HTTP layer has already promised this send the window, so an in-flight
    /// queued send cannot be refused as too soon at the last moment.
    pub fn gift(&self, target: &str, gift: GiftKind, value: &str) -> Result<(), String> {
        let mut inner = self
            .inner
            .lock()
            .map_err(|_| "the peer table is busy".to_owned())?;
        let now = now_ms();
        let (from, name) = (inner.id.clone(), inner.name.clone());
        let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == target) else {
            return Err("no such peer".to_owned());
        };
        let message = json!({
            "v": VERSION,
            "type": "gift",
            "from": from,
            "name": name,
            "to": target,
            "gift": gift.as_str(),
            // A treat carries no mood; an emotion carries its name.
            "value": match gift {
                GiftKind::Emotion => value,
                GiftKind::Treat => "",
            },
        });
        // Only a packet that really left spends the window: a failed send
        // must not silence the next try.
        self.socket
            .send_to(message.to_string().as_bytes(), peer.addr)
            .map_err(|error| error.to_string())?;
        peer.last_sent_gift_ms = now;
        Ok(())
    }

    /// Start a chorus for the room: one broadcast the other ducks join by
    /// receipt. The caller (the intent route) has already validated the move
    /// names against the same official list the wire checks.
    pub fn chorus(&self, id: &str, moves: &[String]) -> Result<(), String> {
        let (from, name) = match self.inner.lock() {
            Ok(inner) => (inner.id.clone(), inner.name.clone()),
            Err(_) => return Err("the peer table is busy".to_owned()),
        };
        let message = json!({
            "v": VERSION,
            "type": "chorus",
            "from": from,
            "name": name,
            "to": "all",
            "id": id,
            "moves": moves,
        });
        self.socket
            .send_to(message.to_string().as_bytes(), ("255.255.255.255", PORT))
            .map(|_| ())
            .map_err(|error| error.to_string())
    }

    /// Whether a gift to `target` may leave now under the one-per-peer
    /// window, without sending. The HTTP route calls this synchronously so
    /// "too soon" is answered while the client still waits, and the queued
    /// send then rides on the promise. False does not spend the window.
    pub fn gift_window_open(&self, target: &str) -> bool {
        let inner = match self.inner.lock() {
            Ok(inner) => inner,
            Err(_) => return false,
        };
        let now = now_ms();
        inner
            .peers
            .iter()
            .find(|peer| peer.id == target)
            .is_some_and(|peer| now.saturating_sub(peer.last_sent_gift_ms) >= GIFT_EVERY_MS)
    }

    /// Lead a room-wide ensemble: one broadcast packet per role, so every
    /// duck plays its own part. The shell passes one `score` of official
    /// names; the core assigns roles by the order of the paired peers.
    pub fn ensemble(&self, id: &str, moves: &[String], sounds: &[String]) -> Result<usize, String> {
        let inner = self
            .inner
            .lock()
            .map_err(|_| "the peer table is busy".to_owned())?;
        let now = now_ms();
        let roles: Vec<&Peer> = inner
            .peers
            .iter()
            .filter(|peer| peer.paired && now.saturating_sub(peer.last_seen_ms) <= PEER_TTL_MS)
            .collect();
        if roles.is_empty() {
            return Err("no paired neighbours".to_owned());
        }
        let count = roles.len();
        for (role, peer) in roles.iter().enumerate() {
            let message = json!({
                "v": VERSION,
                "type": "ensemble",
                "from": inner.id,
                "name": inner.name,
                "to": "all",
                "id": id,
                // The lead holds role 0 of count+1; each neighbour gets the
                // next role of the same whole. The two numbers must agree,
                // or two ducks select the same beat and the room falls apart.
                "role": role + 1,
                "roles": count + 1,
                "moves": moves,
                "sounds": sounds,
            });
            self.socket
                .send_to(message.to_string().as_bytes(), peer.addr)
                .map_err(|error| error.to_string())?;
        }
        Ok(count)
    }

    /// The room this duck can really perform with: peers inside the TTL that
    /// have paired. The chorus publishes this as its "singing with N ducks",
    /// and the ensemble assigns roles only to paired peers, so counting a
    /// visible stranger here would promise a part no packet ever gives it.
    pub fn peer_count(&self) -> u32 {
        let now = now_ms();
        match self.inner.lock() {
            Ok(inner) => inner
                .peers
                .iter()
                .filter(|peer| peer.paired && now.saturating_sub(peer.last_seen_ms) <= PEER_TTL_MS)
                .count() as u32,
            Err(_) => 0,
        }
    }

    /// What `/state.peers` shows. Expired ducks are pruned here, so the list
    /// is what is on the LAN now, not everyone ever heard.
    pub fn snapshot(&self) -> Value {
        let now = now_ms();
        let mut inner = match self.inner.lock() {
            Ok(inner) => inner,
            Err(_) => return json!({ "peers": [] }),
        };
        inner
            .peers
            .retain(|peer| now.saturating_sub(peer.last_seen_ms) <= PEER_TTL_MS);
        let peers: Vec<Value> = inner
            .peers
            .iter()
            .map(|peer| {
                json!({
                    "id": peer.id,
                    "name": peer.name,
                    "addr": peer.addr.to_string(),
                    "replied": peer.replied,
                    "paired": peer.paired,
                    "last_seen_ms": peer.last_seen_ms as u64,
                })
            })
            .collect();
        json!({
            "id": inner.id,
            "name": inner.name,
            "port": PORT,
            "pair_code_set": inner.pair_code.is_some(),
            "peers": peers,
        })
    }

    pub fn take_events(&self) -> Vec<PeerEvent> {
        match self.inner.lock() {
            Ok(mut inner) => std::mem::take(&mut inner.events),
            Err(_) => Vec::new(),
        }
    }

    fn announce(&self) -> std::io::Result<usize> {
        let (id, name) = match self.inner.lock() {
            Ok(inner) => (inner.id.clone(), inner.name.clone()),
            Err(_) => return Ok(0),
        };
        let message = json!({
            "v": VERSION,
            "type": "announce",
            "from": id,
            "name": name,
        });
        self.socket
            .send_to(message.to_string().as_bytes(), ("255.255.255.255", PORT))
    }
}

fn listen(socket: Arc<UdpSocket>, inner: Arc<Mutex<Inner>>) {
    let mut last_announce: Option<Instant> = None;
    let mut buffer = [0u8; MAX_MESSAGE];
    loop {
        if last_announce.is_none_or(|at| at.elapsed() >= ANNOUNCE_EVERY) {
            let (id, name) = match inner.lock() {
                Ok(inner) => (inner.id.clone(), inner.name.clone()),
                Err(_) => return,
            };
            let message = json!({
                "v": VERSION,
                "type": "announce",
                "from": id,
                "name": name,
            });
            let _ = socket.send_to(message.to_string().as_bytes(), ("255.255.255.255", PORT));
            last_announce = Some(Instant::now());
        }
        let Ok((size, source)) = socket.recv_from(&mut buffer) else {
            continue;
        };
        let Ok(message) = serde_json::from_slice::<Value>(&buffer[..size]) else {
            continue;
        };
        let reply = match inner.lock() {
            Ok(mut inner) => ingest(&mut inner, &message, source, now_ms()),
            Err(_) => None,
        };
        if let Some(reply) = reply {
            let _ = socket.send_to(reply.as_bytes(), source);
        }
    }
}

/// One datagram, pure enough to test. Returns a unicast reply when the message
/// asks for one.
fn ingest(inner: &mut Inner, message: &Value, source: SocketAddr, now: u128) -> Option<String> {
    if message.get("v").and_then(Value::as_u64) != Some(VERSION) {
        return None;
    }
    let kind = message.get("type").and_then(Value::as_str)?;
    // Only the five real verbs may touch the peer table: any other type is
    // noise, and noise must not create peers or evict the ducks we know.
    if !matches!(
        kind,
        "announce" | "greet" | "hello" | "pair" | "gift" | "chorus" | "ensemble"
    ) {
        return None;
    }
    let from = message
        .get("from")
        .and_then(Value::as_str)
        .unwrap_or_default();
    if from.is_empty() || from == inner.id {
        return None;
    }
    // The id is an identity, not a sentence: only the documented 8–16
    // lowercase hex shape may enter the peer table or be echoed by /state.
    if !crate::vetbook::is_peer_id(from) {
        return None;
    }
    let name = clean_name(
        message
            .get("name")
            .and_then(Value::as_str)
            .unwrap_or("Duck"),
    );
    match kind {
        "announce" => {
            upsert(inner, from, &name, source, now);
            None
        }
        "greet" => {
            upsert(inner, from, &name, source, now);
            let to = message.get("to").and_then(Value::as_str).unwrap_or("all");
            if to != "all" && to != inner.id {
                return None;
            }
            // A LAN flood must not become a chorus of emotions. One greet per
            // peer per second is both a greeting and a reply — but that window
            // is keyed on the row, and a host that rotates well-formed ids has
            // a fresh row every packet, so it never pays. The source window is
            // what holds there: one host is one greeting a second, whatever id
            // it says it is, the same shape the pair verb's throttle has.
            let remember = 1_000 * 8;
            inner
                .greet_sources
                .retain(|(_, at)| now.saturating_sub(*at) < remember);
            if inner
                .greet_sources
                .iter()
                .any(|(addr, at)| *addr == source.ip() && now.saturating_sub(*at) < 1_000)
            {
                return None;
            }
            if let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == from) {
                if now.saturating_sub(peer.last_greet_ms) < 1_000 {
                    return None;
                }
                peer.last_greet_ms = now;
            }
            inner.greet_sources.push((source.ip(), now));
            inner.events.push(PeerEvent::Greeted {
                from: from.to_owned(),
                name: name.clone(),
            });
            if inner.events.len() > 32 {
                inner.events.remove(0);
            }
            // Replying hello does not make them "answered": the flag is only
            // set when we receive their hello, below.
            Some(
                json!({
                    "v": VERSION,
                    "type": "hello",
                    "from": inner.id,
                    "name": inner.name,
                    "to": from,
                })
                .to_string(),
            )
        }
        "hello" => {
            // A hello only counts from a duck we greeted: the awaiting flag
            // is set by greet() and consumed here. A forged or flooded hello
            // can neither forge "replied" nor crowd the emotion queue.
            let to = message.get("to").and_then(Value::as_str).unwrap_or("all");
            if to != "all" && to != inner.id {
                return None;
            }
            let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == from) else {
                return None;
            };
            if !peer.awaiting {
                return None;
            }
            peer.awaiting = false;
            peer.last_seen_ms = now;
            peer.replied = true;
            inner.events.push(PeerEvent::Replied {
                from: from.to_owned(),
                name,
            });
            if inner.events.len() > 32 {
                inner.events.remove(0);
            }
            None
        }
        "pair" => {
            // A pair is a handshake, not a discovery: the peer must already
            // be visible (announce did that) and BOTH sides must hold the
            // same six digits. A forged code from one side can never make
            // this duck paired — the code is compared with our own.
            //
            // The code is only six digits: without a throttle a LAN client
            // could try every value in seconds. One attempt per source per
            // window, whatever the outcome.
            let offered = message
                .get("code")
                .and_then(Value::as_str)
                .unwrap_or_default();
            let to = message
                .get("to")
                .and_then(Value::as_str)
                .unwrap_or_default();
            let Some(ours) = inner.pair_code.as_deref() else {
                return None;
            };
            // A request (no `to`) and an answer (with a `to`) both carry a
            // guessed code, and both must pay the same window: the id an
            // answer addresses is on the wire in every announce, so leaving
            // that door open would let a client try every value through it.
            let remember = PAIR_EVERY_MS * 8;
            inner
                .pair_attempts
                .retain(|(_, at)| now.saturating_sub(*at) < remember);
            let mut throttled = false;
            for (addr, at) in &inner.pair_attempts {
                if *addr == source.ip() && now.saturating_sub(*at) < PAIR_EVERY_MS {
                    throttled = true;
                }
            }
            if throttled {
                return None;
            }
            inner.pair_attempts.push((source.ip(), now));
            if !valid_code(offered) || offered != ours {
                return None;
            }
            if to.is_empty() || to == inner.id {
                // A request with no "to" (or addressed to us) is the first
                // half: mark them paired and answer with our own code so the
                // sender can mark us too. A packet WITH a "to" is already
                // the answer — mark, but never answer an answer.
                let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == from) else {
                    return None;
                };
                peer.paired = true;
                peer.last_seen_ms = now;
                if to.is_empty() {
                    Some(
                        json!({
                            "v": VERSION,
                            "type": "pair",
                            "from": inner.id,
                            "name": inner.name,
                            "to": from,
                            "code": ours,
                        })
                        .to_string(),
                    )
                } else {
                    None
                }
            } else {
                // Addressed to somebody else: noise.
                None
            }
        }
        "gift" => {
            // A gift is not a discovery: only a duck already in the table may
            // send one, so announce/greet remain the only verbs that create
            // peers. A gift may refresh that peer's last_seen.
            let to = message
                .get("to")
                .and_then(Value::as_str)
                .unwrap_or_default();
            if to != "all" && to != inner.id {
                return None;
            }
            let gift = match message.get("gift").and_then(Value::as_str) {
                Some("treat") => GiftKind::Treat,
                Some("emotion") => GiftKind::Emotion,
                _ => return None,
            };
            let value = message
                .get("value")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_owned();
            // An emotion gift must name a mood this build actually has: the
            // wire refuses it here, so a junk packet spends neither the
            // window nor a place in the event queue. The runtime stays the
            // authority at apply time (a mood could have been swapped since
            // the snapshot).
            if gift == GiftKind::Emotion && !inner.emotions.iter().any(|n| *n == value) {
                return None;
            }
            let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == from) else {
                return None;
            };
            // A visible stranger is not a trusted neighbour: gifts only
            // after both sides typed the same pairing code.
            if !peer.paired {
                return None;
            }
            // One gift per peer per three seconds; extra packets inside the
            // window are dropped silently, exactly like a greet flood.
            if now.saturating_sub(peer.last_gift_ms) < GIFT_EVERY_MS {
                return None;
            }
            peer.last_gift_ms = now;
            peer.last_seen_ms = now;
            inner.events.push(PeerEvent::Gift {
                from: from.to_owned(),
                name,
                gift,
                value,
            });
            if inner.events.len() > 32 {
                inner.events.remove(0);
            }
            None
        }
        "chorus" => {
            // A chorus is not a discovery either: only a known duck may start
            // one, and it is for the whole room by construction.
            let to = message
                .get("to")
                .and_then(Value::as_str)
                .unwrap_or_default();
            if to != "all" && to != inner.id {
                return None;
            }
            let id = message
                .get("id")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_owned();
            if id.is_empty() {
                return None;
            }
            let moves: Vec<String> = message
                .get("moves")
                .and_then(Value::as_array)
                .map(|rows| {
                    rows.iter()
                        .filter_map(Value::as_str)
                        .map(str::to_owned)
                        .collect()
                })
                .unwrap_or_default();
            // A chorus only performs moods this build actually has, and the
            // same 1..=3 count the route enforces. Unknown or oversized
            // packets are noise, not a partial song.
            if moves.is_empty()
                || moves.len() > CHORUS_MAX_MOVES
                || !moves.iter().all(|m| inner.emotions.iter().any(|n| n == m))
            {
                return None;
            }
            let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == from) else {
                return None;
            };
            if !peer.paired {
                return None;
            }
            // One chorus per duck per ten seconds: a bouncing packet must not
            // become a bouncing song.
            if now.saturating_sub(peer.last_chorus_ms) < CHORUS_EVERY_MS {
                return None;
            }
            peer.last_chorus_ms = now;
            peer.last_seen_ms = now;
            inner.events.push(PeerEvent::Chorus {
                from: from.to_owned(),
                name,
                id,
                moves,
            });
            if inner.events.len() > 32 {
                inner.events.remove(0);
            }
            None
        }
        "ensemble" => {
            // Same trust rule as a chorus: only a PAIRED duck may lead a
            // room-wide performance, and every move/sound must name an
            // official mood or the duck's own sound tag.
            let to = message
                .get("to")
                .and_then(Value::as_str)
                .unwrap_or_default();
            if to != "all" && to != inner.id {
                return None;
            }
            let id = message
                .get("id")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_owned();
            if id.is_empty() {
                return None;
            }
            let role = message.get("role").and_then(Value::as_u64).unwrap_or(0) as usize;
            let roles = message.get("roles").and_then(Value::as_u64).unwrap_or(1) as usize;
            // The lead is not a peer row: a full peer table plus the lead is
            // the widest honest ensemble.
            if roles == 0 || roles > MAX_PEERS + 1 || role >= roles {
                return None;
            }
            let moves: Vec<String> = message
                .get("moves")
                .and_then(Value::as_array)
                .map(|rows| {
                    rows.iter()
                        .filter_map(Value::as_str)
                        .map(str::to_owned)
                        .collect()
                })
                .unwrap_or_default();
            let sounds: Vec<String> = message
                .get("sounds")
                .and_then(Value::as_array)
                .map(|rows| {
                    rows.iter()
                        .filter_map(Value::as_str)
                        .map(str::to_owned)
                        .collect()
                })
                .unwrap_or_default();
            // A whole dance is up to 8 beats, unlike the chorus's 1..=3.
            if moves.is_empty() && sounds.is_empty()
                || moves.len() > 8
                || sounds.len() > 8
                || !moves.iter().all(|m| inner.emotions.iter().any(|n| n == m))
                || !sounds
                    .iter()
                    .all(|s| crate::voice::TAGS.contains(&s.as_str()))
            {
                return None;
            }
            let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == from) else {
                return None;
            };
            if !peer.paired || now.saturating_sub(peer.last_ensemble_ms) < CHORUS_EVERY_MS {
                return None;
            }
            peer.last_ensemble_ms = now;
            peer.last_seen_ms = now;
            inner.events.push(PeerEvent::Ensemble {
                from: from.to_owned(),
                name,
                id,
                role,
                roles,
                moves,
                sounds,
            });
            if inner.events.len() > 32 {
                inner.events.remove(0);
            }
            None
        }
        _ => None,
    }
}

/// Remember a sighting of `id`. A peer that is already known keeps its row
/// (and its trust, when it still speaks from the same address).
fn upsert(inner: &mut Inner, id: &str, name: &str, source: SocketAddr, now: u128) {
    if let Some(peer) = inner.peers.iter_mut().find(|peer| peer.id == id) {
        // Trust belongs to an id AT an address: an id that suddenly speaks
        // from somewhere else is a new sighting, not the duck we paired. A
        // real phone that changed networks simply re-pairs with the same
        // six digits.
        if peer.addr != source {
            peer.paired = false;
        }
        peer.name = name.to_owned();
        peer.addr = source;
        peer.last_seen_ms = now;
        return;
    }
    if inner.peers.len() >= MAX_PEERS {
        // Drop the stalest row that is nobody's trusted neighbour. Evicting a
        // paired duck would cost the room a part it was already playing, and
        // a host that rotates ids is exactly the traffic that fills the table
        // — so the stranger's row goes first, and a full table of paired
        // ducks refuses the new sighting instead.
        let victim = inner
            .peers
            .iter()
            .enumerate()
            .filter(|(_, peer)| !peer.paired)
            .min_by_key(|(_, peer)| peer.last_seen_ms)
            .map(|(index, _)| index);
        let Some(index) = victim else {
            return;
        };
        inner.peers.remove(index);
    }
    inner.peers.push(Peer {
        id: id.to_owned(),
        name: name.to_owned(),
        addr: source,
        last_seen_ms: now,
        replied: false,
        awaiting: false,
        last_greet_ms: 0,
        last_gift_ms: 0,
        last_sent_gift_ms: 0,
        last_chorus_ms: 0,
        last_ensemble_ms: 0,
        paired: false,
    });
}

/// Exactly six ASCII digits, nothing else: a code is a human pairing word,
/// not a secret, and no control characters ride in.
fn valid_code(code: &str) -> bool {
    code.len() == 6 && code.bytes().all(|b| b.is_ascii_digit())
}

fn clean_name(name: &str) -> String {
    let trimmed: String = name.chars().filter(|c| !c.is_control()).take(24).collect();
    if trimmed.trim().is_empty() {
        "Duck".to_owned()
    } else {
        trimmed.trim().to_owned()
    }
}

fn now_ms() -> u128 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|elapsed| elapsed.as_millis())
        .unwrap_or(0)
}

/// Eight hex digits, unique enough for a room: the boot time and the pid.
fn fresh_id() -> String {
    let nanos = now_ms();
    let pid = std::process::id() as u128;
    format!("{:08x}", ((nanos ^ (pid << 32)) & 0xffff_ffff) as u32)
}

/// The id a phone kept across launches, or a fresh one. The wire accepts
/// 8–16 lowercase hex digits; anything else is ignored rather than echoed
/// into the peer table — a phone cannot choose a made-up identity shape.
fn stable_id(requested: Option<&str>) -> String {
    requested
        .filter(|id| {
            (8..=16).contains(&id.len())
                && id.bytes().all(|b| matches!(b, b'0'..=b'9' | b'a'..=b'f'))
        })
        .map(str::to_owned)
        .unwrap_or_else(fresh_id)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_phone_id_is_accepted_only_in_the_documented_shape() {
        assert_eq!(stable_id(Some("deadbeef")), "deadbeef");
        assert_eq!(stable_id(Some("0a1b2c3d4e5f")), "0a1b2c3d4e5f");
        // Uppercase, too short, too long and non-hex all fall back to a
        // fresh id rather than entering the peer table as a made-up shape.
        for bad in ["DEADBEEF", "short", "0a1b2c3d4e5f60718", "zzzzzzzz"] {
            let id = stable_id(Some(bad));
            assert_ne!(id, bad);
            assert_eq!(id.len(), 8);
        }
    }

    fn inner() -> Inner {
        Inner {
            id: "self0001".to_owned(),
            name: "Mine".to_owned(),
            peers: Vec::new(),
            events: Vec::new(),
            emotions: vec!["laugh".to_owned(), "excited".to_owned()],
            pair_code: None,
            pair_attempts: Vec::new(),
            greet_sources: Vec::new(),
        }
    }

    /// A visible neighbour, announced but NOT paired.
    fn with_peer(duck: &mut Inner) {
        ingest(
            duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
    }

    /// A visible, PAIRED neighbour: announce, then the two halves of the
    /// pairing handshake. The window bookkeeping uses wall-clock epoch
    /// milliseconds in production; the tests' simulated clock starts near
    /// zero, so every gate that reads `last_*_ms` starts from a "just now"
    /// default. Paired tests therefore talk at t >= 20_000, past the first
    /// window of every counter.
    fn with_paired_peer(duck: &mut Inner) {
        with_peer(duck);
        duck.pair_code = Some("123456".to_owned());
        let reply = ingest(
            duck,
            &json!({ "v": 1, "type": "pair", "from": "0badc0de", "name": "Sunny", "code": "123456" }),
            source(8767),
            1100,
        );
        assert!(reply.is_some(), "the pairing request is answered");
        assert!(duck.peers[0].paired);
    }

    #[test]
    fn an_ensemble_needs_a_paired_peer_and_official_names() {
        let mut duck = inner();
        with_peer(&mut duck);
        let packet = json!({
            "v": 1, "type": "ensemble", "from": "0badc0de", "name": "Sunny",
            "to": "all", "id": "dance1", "role": 0, "roles": 2,
            "moves": ["laugh"], "sounds": ["chirp"],
        });
        ingest(&mut duck, &packet, source(8767), 1200);
        assert!(duck.events.is_empty(), "an unpaired duck led a dance");
        duck.peers[0].paired = true;
        // The ensemble window also reads the "just happened" default on the
        // small simulated clock: the accepted packet goes past it.
        ingest(&mut duck, &packet, source(8767), 20_000);
        assert!(matches!(
            duck.events.last(),
            Some(PeerEvent::Ensemble { role: 0, .. })
        ));
    }

    #[test]
    fn a_visible_stranger_cannot_gift_or_start_a_chorus() {
        let mut duck = inner();
        with_peer(&mut duck);
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny",
                     "to": "self0001", "gift": "treat", "value": "" }),
            source(8767),
            1200,
        );
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "chorus", "from": "0badc0de", "name": "Sunny",
                     "to": "all", "id": "song1", "moves": ["laugh"] }),
            source(8767),
            1300,
        );
        assert!(duck.events.is_empty(), "an unpaired duck touched ours");
        assert!(!duck.peers[0].paired);
    }

    #[test]
    fn a_wrong_pair_code_changes_nothing() {
        let mut duck = inner();
        with_peer(&mut duck);
        duck.pair_code = Some("123456".to_owned());
        let reply = ingest(
            &mut duck,
            &json!({ "v": 1, "type": "pair", "from": "0badc0de", "name": "Sunny", "code": "654321" }),
            source(8767),
            1100,
        );
        assert!(reply.is_none());
        assert!(!duck.peers[0].paired);
        assert!(!valid_code("12345") && !valid_code("1234567") && !valid_code("12x456"));
    }

    #[test]
    fn the_same_code_on_both_sides_pairs_and_answers() {
        let mut duck = inner();
        with_peer(&mut duck);
        duck.pair_code = Some("123456".to_owned());
        let reply = ingest(
            &mut duck,
            &json!({ "v": 1, "type": "pair", "from": "0badc0de", "name": "Sunny", "code": "123456" }),
            source(8767),
            1100,
        );
        let reply: Value =
            serde_json::from_str(&reply.expect("a pair request is answered")).unwrap();
        assert_eq!(reply["type"], "pair");
        assert_eq!(reply["to"], "0badc0de");
        assert_eq!(reply["code"], "123456");
        assert!(duck.peers[0].paired);
        // The answer (with a "to") marks the sender's side but never answers
        // an answer — otherwise two ducks would bounce forever. It arrives
        // past the request's throttle window, as a real reply to a later try.
        let back = ingest(
            &mut duck,
            &json!({ "v": 1, "type": "pair", "from": "0badc0de", "name": "Sunny",
                     "to": "self0001", "code": "123456" }),
            source(8767),
            2_500,
        );
        assert!(back.is_none());
        // Paired now: a real gift lands, once per three seconds. The
        // counters default to "just happened" on the tests' small simulated
        // clock, so the first trusted packet has to arrive past the window.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny",
                     "to": "self0001", "gift": "treat", "value": "" }),
            source(8767),
            20_000,
        );
        assert!(matches!(duck.events.last(), Some(PeerEvent::Gift { .. })));
    }

    /// Trust belongs to an id AT an address: the same id announcing from a
    /// new address is a new sighting and must re-pair, or a stranger who
    /// learned a paired id could inherit its gifts.
    #[test]
    fn a_paired_peer_that_changes_address_is_unpaired() {
        let mut duck = inner();
        with_paired_peer(&mut duck);
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(9999),
            20_000,
        );
        assert!(
            !duck.peers[0].paired,
            "a new address is not the paired duck"
        );
        assert_eq!(duck.peers[0].addr, source(9999), "the sighting moved");
    }

    /// Six digits are brute-forceable at datagram rates: a source gets one
    /// pairing request per window, and the right code inside the window is
    /// not even looked at.
    #[test]
    fn pair_requests_from_one_source_are_throttled() {
        let mut duck = inner();
        with_peer(&mut duck);
        duck.pair_code = Some("123456".to_owned());
        let wrong = json!({ "v": 1, "type": "pair", "from": "0badc0de", "code": "000000" });
        let right = json!({ "v": 1, "type": "pair", "from": "0badc0de", "code": "123456" });
        let answer = json!({ "v": 1, "type": "pair", "from": "0badc0de",
                             "to": "self0001", "code": "123456" });
        let answer_wrong = json!({ "v": 1, "type": "pair", "from": "0badc0de",
                                   "to": "self0001", "code": "000000" });
        assert!(ingest(&mut duck, &wrong, source(8767), 20_000).is_none());
        // An "answer" carrying a guessed code must pay the same window: this
        // was the unthrottled door to enumerating all six digits.
        assert!(ingest(&mut duck, &answer_wrong, source(8767), 20_200).is_none());
        assert!(!duck.peers[0].paired, "the answer door was not throttled");
        // The right code inside the same window is swallowed unread.
        assert!(ingest(&mut duck, &right, source(8767), 20_200).is_none());
        assert!(
            !duck.peers[0].paired,
            "the throttle held the second try back"
        );
        // Past the window the right code pairs and is answered.
        assert!(ingest(&mut duck, &right, source(8767), 21_400).is_some());
        assert!(duck.peers[0].paired);
        // An answer is a pair packet too: inside the request's window it is
        // throttled like any other try.
        assert!(ingest(&mut duck, &answer, source(8767), 21_500).is_none());
        // Past the window the answer is taken (and still not answered).
        assert!(ingest(&mut duck, &answer, source(8767), 23_000).is_none());
        assert!(duck.peers[0].paired);
    }

    fn source(port: u16) -> SocketAddr {
        format!("192.168.1.9:{port}").parse().unwrap()
    }

    /// A host that rotates well-formed ids must not turn into a stream of
    /// greetings: one source is one greet a second, whatever id it claims,
    /// so a flood cannot fire an emotion per packet or evict the paired
    /// neighbour's row.
    #[test]
    fn a_host_rotating_ids_cannot_flood_greets() {
        let mut duck = inner();
        with_paired_peer(&mut duck);
        let paired_row = duck.peers[0].id.clone();
        // The flood comes from another address than the neighbour's, so the
        // test isolates the rotation, not the neighbour's own greeting.
        let flood = "192.168.1.77:8767".parse().unwrap();
        // Six fresh ids from one address inside the same second: the first
        // is a greeting, the rest are the same host talking again.
        let mut answered = 0;
        for (index, id) in ["0badc0d1", "0badc0d2", "0badc0d3", "0badc0d4", "0badc0d5"]
            .iter()
            .enumerate()
        {
            let reply = ingest(
                &mut duck,
                &json!({ "v": 1, "type": "greet", "from": id, "name": "Flood" }),
                flood,
                20_000 + index as u128 * 10,
            );
            if reply.is_some() {
                answered += 1;
            }
        }
        assert_eq!(answered, 1, "one host, one greeting a second");
        assert!(
            duck.peers
                .iter()
                .any(|peer| peer.id == paired_row && peer.paired),
            "the paired neighbour keeps its row"
        );
        // Past the source window the next id is a new greeting again.
        let later = ingest(
            &mut duck,
            &json!({ "v": 1, "type": "greet", "from": "0badc0d6", "name": "Flood" }),
            flood,
            21_500,
        );
        assert!(later.is_some(), "the window is a window, not a ban");
    }

    /// A host that rotates ids cannot evict the paired neighbour it will
    /// never be: when the table is full the stalest stranger goes, and a
    /// table of paired ducks refuses the new sighting outright.
    #[test]
    fn a_full_table_evicts_a_stranger_not_a_paired_duck() {
        let mut duck = inner();
        with_paired_peer(&mut duck);
        let paired_row = duck.peers[0].id.clone();
        // Fill the rest of the table with strangers, the paired duck oldest
        // of all, so a plain "drop the stalest" would evict it.
        duck.peers[0].last_seen_ms = 0;
        let flood = "192.168.1.77:8767".parse().unwrap();
        for index in 0..(MAX_PEERS - 1) {
            ingest(
                &mut duck,
                &json!({ "v": 1, "type": "announce",
                         "from": format!("{:08x}", 0xa000_0000u32 + index as u32),
                         "name": "Stranger" }),
                flood,
                30_000 + index as u128 * 100,
            );
        }
        assert_eq!(duck.peers.len(), MAX_PEERS, "the table is full");
        // One more sighting from another address: the stalest stranger makes
        // room, not the duck (which is the oldest row of all).
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0ff", "name": "Late" }),
            "192.168.1.78:8767".parse().unwrap(),
            31_000,
        );
        assert_eq!(duck.peers.len(), MAX_PEERS);
        assert!(
            duck.peers
                .iter()
                .any(|peer| peer.id == paired_row && peer.paired),
            "the paired neighbour keeps its row"
        );
    }

    /// The chorus's "singing with N ducks" counts the peers it can actually
    /// give a role to: an unpaired stranger is visible but not in the room.
    #[test]
    fn peer_count_counts_only_paired_neighbours() {
        let socket = UdpSocket::bind(("127.0.0.1", 0)).expect("a socket");
        let lan = Lan {
            inner: Arc::new(Mutex::new(inner())),
            socket: Arc::new(socket),
        };
        assert_eq!(lan.peer_count(), 0, "an empty room");
        {
            let mut inner = lan.inner.lock().unwrap();
            with_peer(&mut inner);
            // The TTL is wall-clock, so the sighting has to be "now".
            inner.peers[0].last_seen_ms = now_ms();
        }
        assert_eq!(lan.peer_count(), 0, "a visible stranger is not singing");
        {
            let mut inner = lan.inner.lock().unwrap();
            inner.peers[0].paired = true;
            inner.peers[0].last_seen_ms = now_ms();
        }
        assert_eq!(lan.peer_count(), 1, "a paired neighbour is");
    }

    #[test]
    fn an_announce_is_discovered() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
        assert_eq!(duck.peers.len(), 1);
        assert_eq!(duck.peers[0].name, "Sunny");
        assert!(duck.events.is_empty());
    }

    #[test]
    fn a_greet_is_answered_and_announced() {
        let mut duck = inner();
        let reply = ingest(
            &mut duck,
            &json!({ "v": 1, "type": "greet", "from": "0badc0de", "name": "Sunny", "to": "self0001" }),
            source(8767),
            1000,
        );
        let reply: Value = serde_json::from_str(&reply.expect("a greet is answered")).unwrap();
        assert_eq!(reply["type"], "hello");
        assert_eq!(reply["to"], "0badc0de");
        assert!(matches!(
            duck.events.first(),
            Some(PeerEvent::Greeted { name, .. }) if name == "Sunny"
        ));
    }

    #[test]
    fn the_hello_marks_the_duck_as_replied() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
        // We greeted them (Lan::greet marks the peer): only then can their
        // hello be an answer.
        duck.peers[0].awaiting = true;
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "hello", "from": "0badc0de", "name": "Sunny", "to": "self0001" }),
            source(8767),
            1200,
        );
        assert!(duck.peers[0].replied);
        assert!(matches!(
            duck.events.first(),
            Some(PeerEvent::Replied { .. })
        ));
    }

    #[test]
    fn a_stranger_hello_forges_nothing() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
        // Nobody greeted them: a hello cannot claim to be an answer.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "hello", "from": "0badc0de", "name": "Sunny", "to": "self0001" }),
            source(8767),
            1200,
        );
        assert!(!duck.peers[0].replied);
        assert!(duck.events.is_empty());
    }

    #[test]
    fn a_flood_of_junk_creates_no_peers() {
        let mut duck = inner();
        for index in 0..50 {
            ingest(
                &mut duck,
                &json!({ "v": 1, "type": format!("junk{index}"), "from": format!("f{index:02}"), "name": "spoof" }),
                source(9000 + index as u16),
                1000 + index,
            );
        }
        assert!(duck.peers.is_empty(), "noise must not crowd the table");
        assert!(duck.events.is_empty());
    }

    #[test]
    fn a_hello_flood_becomes_one_answer() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
        duck.peers[0].awaiting = true;
        for index in 0..50 {
            ingest(
                &mut duck,
                &json!({ "v": 1, "type": "hello", "from": "0badc0de", "name": "Sunny", "to": "all" }),
                source(8767),
                1100 + index,
            );
        }
        let replies = duck
            .events
            .iter()
            .filter(|event| matches!(event, PeerEvent::Replied { .. }))
            .count();
        assert_eq!(replies, 1, "one greet, one answer, however many hellos");
    }

    #[test]
    fn a_gift_from_a_known_peer_becomes_an_event() {
        let mut duck = inner();
        with_paired_peer(&mut duck);
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "self0001", "gift": "treat", "value": "" }),
            source(8767),
            20_000,
        );
        assert_eq!(duck.peers.len(), 1);
        // The gift is not a discovery, but it keeps the sender alive.
        assert_eq!(duck.peers[0].last_seen_ms, 20_000);
        assert_eq!(duck.peers[0].last_gift_ms, 20_000);
        match duck.events.first() {
            Some(PeerEvent::Gift {
                from,
                name,
                gift,
                value,
            }) => {
                assert_eq!(from, "0badc0de");
                assert_eq!(name, "Sunny");
                assert_eq!(*gift, GiftKind::Treat);
                assert!(value.is_empty());
            }
            other => panic!("expected a gift, got {other:?}"),
        }
    }

    #[test]
    fn a_gift_from_a_stranger_creates_no_peer_and_no_event() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "9badc0de", "name": "Ghost", "to": "all", "gift": "treat", "value": "" }),
            source(8767),
            10_000,
        );
        assert!(duck.peers.is_empty(), "a gift must not create a peer");
        assert!(duck.events.is_empty());
    }

    #[test]
    fn a_gift_for_another_duck_is_ignored() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "0badc0df", "gift": "treat", "value": "" }),
            source(8767),
            10_000,
        );
        assert!(duck.events.is_empty());
    }

    #[test]
    fn a_gift_flood_is_one_gift() {
        let mut duck = inner();
        with_paired_peer(&mut duck);
        for index in 0..20 {
            ingest(
                &mut duck,
                &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "all", "gift": "treat", "value": "" }),
                source(8767),
                20_000 + index * 100,
            );
        }
        let gifts = duck
            .events
            .iter()
            .filter(|event| matches!(event, PeerEvent::Gift { .. }))
            .count();
        assert_eq!(gifts, 1, "one gift per peer per three seconds");
        // One millisecond past the window it is a new gift.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "all", "gift": "emotion", "value": "excited" }),
            source(8767),
            23_001,
        );
        assert_eq!(duck.events.len(), 2);
    }

    #[test]
    fn a_chorus_from_a_known_peer_becomes_an_event() {
        let mut duck = inner();
        with_paired_peer(&mut duck);
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "chorus", "from": "0badc0de", "name": "Sunny", "to": "all", "id": "c1", "moves": ["laugh", "excited"] }),
            source(8767),
            20_000,
        );
        assert!(matches!(
            duck.events.first(),
            Some(PeerEvent::Chorus { id, moves, .. })
                if id == "c1" && moves == &vec!["laugh".to_owned(), "excited".to_owned()]
        ));
    }

    #[test]
    fn a_chorus_gates_like_a_gift() {
        let mut duck = inner();
        // A stranger's chorus creates no peer and no event.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "chorus", "from": "9badc0de", "name": "Ghost", "to": "all", "id": "c1", "moves": ["laugh"] }),
            source(8767),
            1000,
        );
        assert!(duck.peers.is_empty());
        assert!(duck.events.is_empty());
        with_paired_peer(&mut duck);
        // An unknown move refuses the whole song; the window is not spent.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "chorus", "from": "0badc0de", "name": "Sunny", "to": "all", "id": "c1", "moves": ["moonwalk"] }),
            source(8767),
            20_000,
        );
        assert!(duck.events.is_empty());
        // Four moves is over the budget.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "chorus", "from": "0badc0de", "name": "Sunny", "to": "all", "id": "c1", "moves": ["laugh", "laugh", "laugh", "laugh"] }),
            source(8767),
            20_000,
        );
        assert!(duck.events.is_empty());
        // A real one lands, and a flood inside ten seconds is one song.
        for index in 0..20 {
            ingest(
                &mut duck,
                &json!({ "v": 1, "type": "chorus", "from": "0badc0de", "name": "Sunny", "to": "all", "id": format!("c{index}"), "moves": ["laugh"] }),
                source(8767),
                20_000 + index * 100,
            );
        }
        let songs = duck
            .events
            .iter()
            .filter(|event| matches!(event, PeerEvent::Chorus { .. }))
            .count();
        assert_eq!(songs, 1, "one chorus per peer per ten seconds");
    }

    #[test]
    fn an_unknown_emotion_is_refused_at_the_wire() {
        // The official list lives here now: an emotion gift for a mood this
        // build does not have is refused before it can spend the window or
        // take a place in the event queue. The runtime stays the authority
        // at apply time (a mood could have been swapped since the snapshot).
        let mut duck = inner();
        with_paired_peer(&mut duck);
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "all", "gift": "emotion", "value": "moonwalk" }),
            source(8767),
            20_000,
        );
        assert!(duck.events.is_empty());
        // The window is not spent by a refused gift: a real one right after
        // still lands.
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "all", "gift": "emotion", "value": "laugh" }),
            source(8767),
            20_000,
        );
        assert!(matches!(
            duck.events.first(),
            Some(PeerEvent::Gift { gift: GiftKind::Emotion, value, .. }) if value == "laugh"
        ));
    }

    #[test]
    fn an_unknown_gift_is_ignored() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "announce", "from": "0badc0de", "name": "Sunny" }),
            source(8767),
            1000,
        );
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "gift", "from": "0badc0de", "name": "Sunny", "to": "all", "gift": "rocket", "value": "" }),
            source(8767),
            10_000,
        );
        assert!(duck.events.is_empty());
    }

    #[test]
    fn the_sender_keeps_one_gift_per_peer() {
        let socket = UdpSocket::bind(("127.0.0.1", 0)).expect("bind a test socket");
        let peer = Peer {
            id: "0badc0de".to_owned(),
            name: "Sunny".to_owned(),
            addr: "127.0.0.1:9".parse().unwrap(),
            last_seen_ms: 1,
            replied: false,
            awaiting: false,
            last_greet_ms: 0,
            last_gift_ms: 0,
            last_sent_gift_ms: 0,
            last_chorus_ms: 0,
            last_ensemble_ms: 0,
            paired: true,
        };
        let lan = Lan {
            inner: Arc::new(Mutex::new(Inner {
                id: "self0001".to_owned(),
                name: "Mine".to_owned(),
                peers: vec![peer],
                events: Vec::new(),
                emotions: vec!["laugh".to_owned()],
                pair_code: None,
                pair_attempts: Vec::new(),
                greet_sources: Vec::new(),
            })),
            socket: Arc::new(socket),
        };
        assert_eq!(lan.gift("0badc0de", GiftKind::Treat, ""), Ok(()));
        // One gift per peer per three seconds, across kinds: the route asks
        // gift_window_open before queueing, and the send itself trusts the
        // promise the route made.
        assert!(!lan.gift_window_open("0badc0de"));
        assert_eq!(lan.gift("0badc0de", GiftKind::Emotion, "excited"), Ok(()));
        // An unknown peer has no window at all.
        assert!(!lan.gift_window_open("9badc0de"));
        assert_eq!(
            lan.gift("9badc0de", GiftKind::Treat, ""),
            Err("no such peer".to_owned())
        );
    }

    #[test]
    fn our_own_messages_are_ignored() {
        let mut duck = inner();
        ingest(
            &mut duck,
            &json!({ "v": 1, "type": "greet", "from": "self0001", "name": "Mine", "to": "all" }),
            source(8767),
            1000,
        );
        assert!(duck.peers.is_empty());
        assert!(duck.events.is_empty());
    }
}
