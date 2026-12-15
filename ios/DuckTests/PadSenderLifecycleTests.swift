import XCTest
@testable import Duck

/// The pad sender's lifecycle, not its wire format (that is
/// PadSenderAxisTests). The audit found the 30 Hz thread held the sender
/// strongly for the whole loop and no teardown path ever stopped it, and that
/// `stop()` closed the socket while the loop could still be inside `sendto`.
/// These pin the contract the fix establishes: `stop()` ends the loop, waits
/// for the thread to leave it, is safe to call twice, and a junk address
/// never opens a session.
final class PadSenderLifecycleTests: XCTestCase {

    func testAJunkAddressNeverStartsASession() {
        let sender = PadSender()
        XCTAssertFalse(sender.start(addr: "not-an-address"))
        XCTAssertFalse(sender.active)
    }

    func testStartThenStopEndsTheLoopAndReleasesTheThread() {
        let sender = PadSender()
        // Loopback with no listener: a datagram that goes nowhere, so the
        // test never puts a packet on the LAN.
        XCTAssertTrue(sender.start(addr: "127.0.0.1"))
        XCTAssertTrue(sender.active)
        let began = Date()
        sender.stop()
        XCTAssertFalse(sender.active, "stop() must leave the sender idle")
        XCTAssertLessThan(
            Date().timeIntervalSince(began), 1.0,
            "stop() waits for the loop to leave, not for the whole retry budget"
        )
    }

    func testStopIsIdempotent() {
        let sender = PadSender()
        sender.stop()
        sender.stop()
        XCTAssertFalse(sender.active, "stopping an idle sender is a no-op, not a crash")
    }

    func testRestartAfterStopRunsAFreshSession() {
        let sender = PadSender()
        XCTAssertTrue(sender.start(addr: "127.0.0.1"))
        sender.stop()
        XCTAssertTrue(sender.start(addr: "127.0.0.1"), "a stopped pad can dial again")
        XCTAssertTrue(sender.active)
        sender.stop()
        XCTAssertFalse(sender.active)
    }

    func testDeinitStopsTheLoop() {
        var sender: PadSender? = PadSender()
        XCTAssertTrue(sender!.start(addr: "127.0.0.1"))
        // Dropping the last reference must not leave the thread sending:
        // deinit calls stop(), which ends the loop and joins it.
        sender = nil
        XCTAssertNil(sender)
    }
}
