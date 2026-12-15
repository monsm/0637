import Darwin
import Foundation

/// This phone as the official DKPD pad — the iOS half of the protocol in
/// `upstream/microduck/docs/robot/udp-pad.md`.
///
/// 28 bytes, little-endian, thirty times a second, exactly the packet a
/// laptop or a pad sends the robot: magic "DKPD", version 1, a wrapping
/// seq, the sender's own clock, six axes and a button word. The receiving
/// half is the core's `pad.rs` on the other phone, still gated by the pair
/// code — this sender only dials paired neighbours.
///
/// Raw BSD sockets, not URLSession: this is a datagram at 30 Hz, and the
/// shell's joystick is the only input it reads.
final class PadSender {
    private var target = sockaddr_in()
    private var thread: Thread?
    private var running = false
    /// Bumped by every stop(), so a thread that outlived its own stop (a
    /// timed-out wait) can tell it is stale and leave even if a new start
    /// has set `running` back to true.
    private var generation: UInt64 = 0
    private var seq: UInt32 = 0
    /// Signalled by the sender thread as it leaves its loop, so `stop()` can
    /// know the socket's only user is gone before it starts another.
    private var exited = DispatchSemaphore(value: 0)

    /// The stick, read every frame; the shell owns it.
    var stickX = 0.0
    var stickY = 0.0

    /// Dial one paired neighbour; false for a junk address.
    func start(addr: String) -> Bool {
        let host = addr.components(separatedBy: ":").first ?? addr
        var address = sockaddr_in()
        address.sin_family = sa_family_t(AF_INET)
        address.sin_port = in_port_t(4210).bigEndian
        guard inet_pton(AF_INET, host, &address.sin_addr) == 1 else { return false }
        stop()
        let socket = Darwin.socket(AF_INET, SOCK_DGRAM, 0)
        guard socket >= 0 else { return false }
        target = address
        running = true
        // A fresh token per start: a stale signal from a thread that has
        // already left can never make this start's stop() return early.
        let exited = DispatchSemaphore(value: 0)
        self.exited = exited
        let generation = self.generation
        // The socket belongs to the loop, not to the object: the thread is
        // its only user, so it opens and closes it on its own thread and
        // `stop()` never closes a descriptor the loop may still be inside
        // `sendto` on. The strong binding is scoped to one frame, never held
        // across the sleep, so a live thread does not keep the sender (or
        // its controller) alive.
        let thread = Thread { [weak self] in
            defer {
                Darwin.close(socket)
                exited.signal()
            }
            var buffer = [UInt8](repeating: 0, count: 28)
            while true {
                if let self, self.running, self.generation == generation {
                    self.sendFrame(socket: socket, buffer: &buffer)
                } else {
                    return
                }
                Thread.sleep(forTimeInterval: 0.033)
            }
        }
        thread.name = "duck-pad-sender"
        self.thread = thread
        thread.start()
        return true
    }

    /// One 28-byte frame on the wire: magic, version, a wrapping seq, this
    /// phone's clock, the two stick axes, zeros for the rest.
    private func sendFrame(socket: Int32, buffer: inout [UInt8]) {
        seq &+= 1
        buffer[0] = UInt8(ascii: "D"); buffer[1] = UInt8(ascii: "K")
        buffer[2] = UInt8(ascii: "P"); buffer[3] = UInt8(ascii: "D")
        buffer[4] = 1 // version
        buffer[5] = 0 // flags
        Self.putU32(&buffer, 6, seq)
        Self.putU32(&buffer, 10, UInt32(truncatingIfNeeded: Int(Date().timeIntervalSince1970 * 1000)))
        // The official axes: lx = left_x at 14, ly = left_y at 16
        // (audit drift #8: these writes used to be swapped). The
        // receiver drives vx = ly*0.4 and wz = -lx — the same twist
        // the shell's own tick applies to this stick — so stickX
        // goes to lx and -stickY to ly. Raw values: the receiver
        // owns the deadzone.
        let axes = Self.axes(stickX: stickX, stickY: stickY)
        Self.putI16(&buffer, 14, axes.lx)
        Self.putI16(&buffer, 16, axes.ly)
        // rx, ry, lt, rt and the button word stay zero: the sender
        // keeps the verbs the receiving shell's own controls own.
        var destination = target
        buffer.withUnsafeBytes { raw in
            withUnsafePointer(to: &destination) { pointer in
                pointer.withMemoryRebound(to: sockaddr.self, capacity: 1) { sockaddrPointer in
                    _ = sendto(
                        socket,
                        raw.baseAddress,
                        raw.count,
                        0,
                        sockaddrPointer,
                        socklen_t(MemoryLayout<sockaddr_in>.size)
                    )
                }
            }
        }
    }

    /// Stop the loop and wait for the thread to leave it. The wait bounds
    /// the sender's own 33 ms sleep, so a caller on the main thread (a
    /// teardown, a background switch) is never held for long, and it lets
    /// the thread close its socket instead of racing it.
    func stop() {
        generation &+= 1
        running = false
        if let thread, thread.isExecuting, Thread.current !== thread {
            thread.cancel()
            // The token is signalled once, by this thread as it leaves. A
            // deinit reached from the sender thread itself cannot wait for
            // that signal (it is the one that would give it), so it only
            // asks the loop to end.
            _ = exited.wait(timeout: .now() + 0.5)
        }
        self.thread = nil
    }

    deinit { stop() }

    var active: Bool { running }

    /// One frame's stick, as the wire carries it: lx = left_x, ly = left_y,
    /// each clamped to ±1 and scaled to ±32767. The parity this must hold is
    /// receiver-vs-shell (audit drift #8): the core's pad receiver drives
    /// `vx = deadzone(ly)*0.4, wz = -deadzone(lx)*1.0`, while this shell's
    /// own tick drives `vx = -stickY*0.4, wz = -stickX*1.0` — so lx carries
    /// stickX and ly carries -stickY, and a duck driven from a neighbour's
    /// phone moves exactly like the duck on this screen. Pure so the axis
    /// order can be unit-tested without a socket.
    static func axes(stickX: Double, stickY: Double) -> (lx: Int16, ly: Int16) {
        let lx = Int16((max(-1.0, min(1.0, stickX)) * 32767).rounded())
        let ly = Int16((max(-1.0, min(1.0, -stickY)) * 32767).rounded())
        return (lx: lx, ly: ly)
    }

    private static func putU32(_ buffer: inout [UInt8], _ at: Int, _ value: UInt32) {
        let little = value.littleEndian
        buffer[at] = UInt8(truncatingIfNeeded: little)
        buffer[at + 1] = UInt8(truncatingIfNeeded: little >> 8)
        buffer[at + 2] = UInt8(truncatingIfNeeded: little >> 16)
        buffer[at + 3] = UInt8(truncatingIfNeeded: little >> 24)
    }

    private static func putI16(_ buffer: inout [UInt8], _ at: Int, _ value: Int16) {
        let little = UInt16(bitPattern: value).littleEndian
        buffer[at] = UInt8(truncatingIfNeeded: little)
        buffer[at + 1] = UInt8(truncatingIfNeeded: little >> 8)
    }
}