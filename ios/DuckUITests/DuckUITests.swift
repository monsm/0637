import XCTest

/// Taps the app's own controls.
///
/// `ios/scripts/sim-drive.sh` proves the core through the intent API; this
/// proves the shell is wired to it. The interface is the live duck — the skill
/// ring and the time-machine sheet — so the test opens the ring, picks a
/// skill, and drives the sheet's buttons, asserting the label the status panel
/// shows (fed from the same core status the Python session asserts on).
final class DuckUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        // Portrait is the product; a simulator that was last used in
        // landscape would otherwise validate the wrong shell.
        XCUIDevice.shared.orientation = .portrait
        app = XCUIApplication()
        // The assertions below look for the English word the shell shows for
        // `walk`/`stand`. Pin the language so a Chinese simulator does not
        // turn every wait into a 180 s timeout.
        app.launchArguments += ["-duck.language", "EN"]
        app.launch()
        let deadline = Date().addingTimeInterval(10)
        while Date() < deadline && app.frame.height <= app.frame.width {
            usleep(100_000)
        }
        XCTAssertTrue(
            app.frame.height > app.frame.width,
            "the app did not launch in portrait (\(app.frame))"
        )
    }

    override func tearDownWithError() throws {
        XCUIDevice.shared.orientation = .portrait
        // A failed test must not leave the self-play switch on for the next
        // one: its own beats would reset the clock the sleep test needs, and
        // a test that fails mid-way skips its own cleanup.
        let chip = app.descendants(matching: .any)["stage-self-play"].firstMatch
        if chip.exists, chip.isHittable, (chip.value as? String) == "on" {
            chip.tap()
        }
    }

    private func labelElement() -> XCUIElement {
        // Any element type: SwiftUI may expose a labelled Text as a static
        // text or as a container element, and the test cares about the id.
        app.descendants(matching: .any)["duck-label"].firstMatch
    }

    /// Poll the visible label until it is one of `wanted`, returning the last
    /// value seen. Polling rather than `waitForExistence` because the label
    /// changes while the element stays put.
    private func waitForLabel(_ wanted: [String], timeout: TimeInterval) -> String {
        let deadline = Date().addingTimeInterval(timeout)
        var last = ""
        while Date() < deadline {
            let element = labelElement()
            // The live bar is the one the test watches; the sheet has its own.
            let visible = element.firstMatch
            if visible.exists {
                last = visible.label
                if wanted.contains(last) { return last }
            }
            usleep(100_000)
        }
        return last
    }

    /// Any element carrying the identifier, whatever element TYPE SwiftUI
    /// gave it - plain-styled buttons have surfaced as "other" elements.
    private func anyElement(_ id: String) -> XCUIElement {
        app.descendants(matching: .any).matching(identifier: id).firstMatch
    }

    /// Direction A moved the Director switch off the Live screen: the door
    /// is More -> Play more -> Director, and the page closes itself into the
    /// viewfinder (same handover the postcards empty state uses).
    private func openDirector() {
        let more = app.buttons["duck-more"]
        XCTAssertTrue(more.waitForExistence(timeout: 10), "the More button is missing")
        more.tap()
        let playMore = app.buttons["more-playmore"]
        XCTAssertTrue(playMore.waitForExistence(timeout: 10), "the Play-more row is missing")
        playMore.tap()
        // The third door: the Director row on the Play-more page. It is a
        // list row, so match by identifier whatever element type SwiftUI
        // gave it (anyElement), then the page closes itself into the
        // viewfinder.
        let director = anyElement("surface-toggle")
        XCTAssertTrue(director.waitForExistence(timeout: 10), "no Director switch on Play more")
        director.tap()
    }

    /// Open the More drawer: one tap from the stage (B4 §2).
    private func openMore() {
        let more = app.buttons["duck-more"]
        XCTAssertTrue(more.waitForExistence(timeout: 10), "the More button is missing")
        more.tap()
        XCTAssertTrue(
            app.staticTexts["more-title"].waitForExistence(timeout: 10),
            "the More drawer did not open"
        )
    }

    /// Close the drawer again; a function sheet that opened on top of it
    /// leaves the drawer underneath.
    private func closeMore() {
        let close = app.buttons["more-close"]
        if close.waitForExistence(timeout: 5) {
            var swipes = 0
            while !close.isHittable && swipes < 8 {
                app.swipeDown()
                swipes += 1
            }
            if close.isHittable { close.tap() }
        }
        // The drawer has to be gone before the next drawer opens, or the tap
        // lands on a sheet that is still animating away.
        let gone = XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: app.staticTexts["more-title"]
        )
        _ = XCTWaiter.wait(for: [gone], timeout: 5)
    }

    /// Open a skill from the ring.
    private func pickSkill(_ name: String) throws {
        let skills = app.buttons["duck-skills"]
        XCTAssertTrue(skills.waitForExistence(timeout: 10), "the skills button is missing")
        skills.tap()
        // The ring's entry carries a unique id: the same skill name can appear
        // in more than one place once the shell has a ring and a sheet.
        let option = app.buttons["ring-\(name)"]
        XCTAssertTrue(
            option.waitForExistence(timeout: 10),
            "the skill ring has no \(name)"
        )
        option.tap()
    }

    /// Scroll a sheet until a control is actually tappable. The instrument
    /// sheet opens at its medium detent, where the lower cards live below the
    /// fold; XCUITest's existence check alone would pass on an unreachable
    /// element and the tap would fail.
    private func bringIntoView(
        _ element: XCUIElement,
        scroll: XCUIElement,
        maxSwipes: Int = 5
    ) {
        var swipes = 0
        while !(element.exists && element.isHittable) && swipes < maxSwipes {
            guard scroll.exists else { break }
            scroll.swipeUp()
            swipes += 1
        }
    }

    /// A menu item, found wherever SwiftUI put it. The popup's container
    /// element type varies by iOS version, so this searches every button
    /// descendant by identifier and falls back to the visible label.
    private func menuButton(_ id: String, _ titles: [String]) -> XCUIElement {
        let byId = app.descendants(matching: .button)[id]
        if byId.waitForExistence(timeout: 8) { return byId }
        let predicate = NSPredicate(
            format: titles.map { _ in "label BEGINSWITH %@" }.joined(separator: " OR "),
            argumentArray: titles
        )
        return app.descendants(matching: .button).matching(predicate).firstMatch
    }

    func testTheShellDrivesTheCore() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )

        let ready = waitForLabel(["walk", "stand"], timeout: 180)
        XCTAssertTrue(
            ["walk", "stand"].contains(ready),
            "the 50 Hz loop never drove the duck: label=\(ready)"
        )

        // A skill from the ring. The moving label lasts only as long as the
        // move itself — under a second — and XCTest's own element query can
        // take longer than that on a busy simulator runner. Assert the durable
        // verdict the shell keeps from duck_core_trigger_skill's return value:
        // it proves the button reached the core and the core accepted it.
        try pickSkill("roulade")
        let verdict = app.staticTexts["duck-last-skill"]
        XCTAssertTrue(
            verdict.waitForExistence(timeout: 20),
            "the roulade ring entry did not reach the core"
        )
        XCTAssertEqual(verdict.label, "roulade", "the ring started the wrong skill")
        _ = waitForLabel(["walk", "stand"], timeout: 30)

        // The time machine: freeze, step, resume.
        let time = app.buttons["duck-time"]
        XCTAssertTrue(time.waitForExistence(timeout: 10), "the time button is missing")
        time.tap()
        // The sheet's own title, by identifier: the visible text changes with
        // the language, and the test must not depend on which one is saved.
        XCTAssertTrue(
            app.staticTexts["sheet-title"].waitForExistence(timeout: 10),
            "the instrument sheet did not open"
        )
        let freeze = app.buttons["time-pause.fill"]
        XCTAssertTrue(freeze.waitForExistence(timeout: 5), "the freeze button is missing")
        freeze.tap()
        XCTAssertTrue(
            app.buttons["time-play.fill"].waitForExistence(timeout: 5),
            "freeze did not flip to resume"
        )
        app.buttons["time-play.fill"].tap()

        // The companion card and the vet book's export are real controls on
        // the first screen, not hidden behind More.
        XCTAssertTrue(
            app.progressIndicators["care-hunger"].waitForExistence(timeout: 5),
            "the companion card has no hunger bar"
        )
        XCTAssertTrue(
            app.staticTexts["quests-title"].waitForExistence(timeout: 5),
            "the quests card is missing"
        )
        let sheetScroll = app.scrollViews.firstMatch
        let export = app.buttons["export-vetbook"]
        bringIntoView(export, scroll: sheetScroll)
        XCTAssertTrue(export.waitForExistence(timeout: 5), "the vet book export is missing")
        XCTAssertTrue(export.isHittable, "the vet book export is not tappable")

        // The user's own model: the editor is reachable and its controls exist.
        let aiOpen = app.buttons["ai-open"]
        bringIntoView(aiOpen, scroll: sheetScroll)
        XCTAssertTrue(aiOpen.waitForExistence(timeout: 5), "no AI companion entry")
        aiOpen.tap()
        XCTAssertTrue(
            app.staticTexts["ai-title"].waitForExistence(timeout: 10),
            "the AI companion sheet did not open"
        )
        XCTAssertTrue(
            app.textFields["ai-endpoint"].waitForExistence(timeout: 5),
            "the AI sheet has no endpoint field"
        )
        app.buttons["ai-close"].tap()
        XCTAssertTrue(
            app.staticTexts["sheet-title"].waitForExistence(timeout: 5),
            "closing the AI sheet did not return to the instrument"
        )
        // The header scrolled away with the rest of the sheet content; bring
        // its close target back before using it.
        let sheetClose = app.buttons["sheet-close"]
        var scrollBack = 0
        while !sheetClose.isHittable && scrollBack < 5 {
            sheetScroll.swipeDown()
            scrollBack += 1
        }

        // Close the sheet with its own button: in a portrait medium detent a
        // swipe scrolls the sheet's ScrollView instead of dismissing it.
        XCTAssertTrue(sheetClose.waitForExistence(timeout: 5), "the sheet has no close button")
        sheetClose.tap()
        let gone = XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: app.staticTexts["sheet-title"]
        )
        XCTAssertEqual(
            XCTWaiter.wait(for: [gone], timeout: 5),
            .completed,
            "the sheet did not close"
        )
        // The block program: add "when clap, roll over" through the editor and
        // see the block it created. The engine itself is exercised by
        // sim-drive's clap test; this proves the control is wired to it. It
        // now lives in the More drawer (B4 §2), one tap from the stage.
        openMore()
        let rulesButton = app.buttons["more-blocks"]
        XCTAssertTrue(rulesButton.waitForExistence(timeout: 10), "the drawer has no Blocks row")
        rulesButton.tap()
        XCTAssertTrue(
            app.staticTexts["rules-title"].waitForExistence(timeout: 10),
            "the block editor did not open"
        )
        let addRule = app.buttons["rule-add"]
        XCTAssertTrue(addRule.waitForExistence(timeout: 5), "the Add block button is missing")
        addRule.tap()
        XCTAssertTrue(
            app.otherElements["rule-0"].waitForExistence(timeout: 5)
                || app.staticTexts.matching(NSPredicate(format: "label CONTAINS %@", "roulade")).firstMatch.waitForExistence(timeout: 5),
            "the rule was not added to the list"
        )
        app.buttons["rules-close"].tap()
        let rulesGone = XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: app.staticTexts["rules-title"]
        )
        XCTAssertEqual(
            XCTWaiter.wait(for: [rulesGone], timeout: 5),
            .completed,
            "the block editor did not close"
        )
        closeMore()
        // The neighbours sheet: with no second phone in CI it must say so
        // rather than sit blank, and its close target must work.
        openMore()
        let peersButton = app.buttons["more-peers"]
        XCTAssertTrue(peersButton.waitForExistence(timeout: 10), "the drawer has no Neighbours row")
        peersButton.tap()
        XCTAssertTrue(
            app.staticTexts["peers-title"].waitForExistence(timeout: 10),
            "the neighbours sheet did not open"
        )
        XCTAssertTrue(
            app.staticTexts["peers-empty"].waitForExistence(timeout: 5),
            "an empty LAN has no empty-state line"
        )
        app.buttons["peers-close"].tap()
        closeMore()
        let after = waitForLabel(["walk", "stand"], timeout: 30)
        XCTAssertTrue(
            ["walk", "stand"].contains(after),
            "the duck stopped after the time machine: label=\(after)"
        )

        // Director mode: the camera is unavailable in the simulator, and the
        // app must keep rendering the studio view and driving the duck rather
        // than prompt, block, or go black.
        // The camera is one tap on the top bar (the rest of the old chips
        // live behind the shell menu). Entering Director must not stop the
        // duck even though the simulator has no camera.
        openDirector()
        usleep(1_500_000)
        let inDirector = waitForLabel(["walk", "stand"], timeout: 20)
        XCTAssertTrue(
            ["walk", "stand"].contains(inDirector),
            "the duck stopped in Director mode: label=\(inDirector)"
        )
        // The shutter is real: it reads the frame back, writes a PNG and opens
        // the preview, even with no camera (the studio is the room then).
        let shutter = app.buttons["duck-photo"]
        XCTAssertTrue(shutter.waitForExistence(timeout: 10), "no Director shutter")
        shutter.tap()
        let preview = app.descendants(matching: .any)
            .matching(identifier: "photo-preview")
            .firstMatch
        XCTAssertTrue(preview.waitForExistence(timeout: 15), "the Director photo never reached a preview")
        // The caption is read from /state asynchronously; wait for the real
        // line (never empty) before keeping, or the postcard band is bare.
        XCTAssertTrue(
            app.staticTexts["postcard-caption"].waitForExistence(timeout: 10),
            "the postcard preview has no caption yet"
        )
        // Keep writes the composed postcard (frame + caption band + date)
        // into Documents/Postcards; CI publishes the newest one as the
        // acceptance artifact. The button must really flip to "kept".
        let keep = app.buttons["photo-keep"]
        XCTAssertTrue(keep.waitForExistence(timeout: 5), "the photo preview has no keep button")
        keep.tap()
        let kept = XCTNSPredicateExpectation(
            predicate: NSPredicate(
                format: "label CONTAINS %@ OR label CONTAINS %@",
                "Kept", "已收藏"
            ),
            object: keep
        )
        XCTAssertEqual(
            XCTWaiter.wait(for: [kept], timeout: 10),
            .completed,
            "keeping the photo did not write a postcard"
        )
        let photoClose = app.buttons["photo-close"]
        XCTAssertTrue(photoClose.waitForExistence(timeout: 5), "the photo preview has no close button")
        photoClose.tap()
        XCTAssertTrue(
            shutter.waitForExistence(timeout: 10),
            "the shutter did not return after the photo preview closed"
        )
        openDirector()
        let backLive = waitForLabel(["walk", "stand"], timeout: 20)
        XCTAssertTrue(
            ["walk", "stand"].contains(backLive),
            "the duck stopped after leaving Director: label=\(backLive)"
        )
    }

    /// The DKPD sender's UI: with a fixture peer, the paired-peer gift rows
    /// and the pad-send chip must actually be on the sheet — the chip used
    /// to be built inside the gift-emotion action closure and never entered
    /// the tree (FE-1). Tapping gift-emotion must survive (the core refuses
    /// a gift to a fixture id, which is honest), and tapping pad-send must
    /// flip the chip into its driving label.
    func testPairedPeerRowsRenderAndRespond() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        app.terminate()
        app.launchArguments += ["-duck.peerFixture", "YES"]
        app.launch()
        openMore()
        let peersButton = app.buttons["more-peers"]
        XCTAssertTrue(peersButton.waitForExistence(timeout: 10), "the drawer has no Neighbours row")
        // Bisect at the drawer: its badge reads the same controller.peers
        // the sheet will read, so this splits "fixture never reached the
        // controller" from "the sheet failed to render it".
        let badge = app.staticTexts["1/3"]
        XCTAssertTrue(
            badge.waitForExistence(timeout: 5)
                || peersButton.label.contains("1/3"),
            "the fixture peer never reached the controller (badge='\(peersButton.label)')"
        )
        peersButton.tap()
        XCTAssertTrue(
            app.staticTexts["peers-title"].waitForExistence(timeout: 10),
            "the neighbours sheet did not open"
        )
        XCTAssertFalse(
            app.staticTexts["peers-empty"].exists,
            "the sheet still shows the empty state with a fixture peer"
        )
        // The chips live inside a sheet-presented ForEach row; XCUITest's
        // element TYPE for a plain-styled button has drifted before, so
        // query any element carrying the identifier rather than betting on
        // one type - the tree itself was already proven above.
        let treat = anyElement("gift-treat-fixture")
        if !treat.exists {
            // The bisect proved the row composes; dump the identifiers the
            // tree actually carries, so the next fix is not another guess.
            let lines = app.debugDescription.split(separator: "\n")
            let hits = lines.enumerated().compactMap { offset, line -> String? in
                let text = String(line)
                return text.contains("peer-row") || text.contains("gift")
                    || text.contains("pad-send") || text.contains("Sunny")
                    ? "\(offset): \(text.prefix(160))"
                    : nil
            }
            print("TREE-DIAG lines=\(lines.count) hits=\(hits.prefix(16))")
            let anyIds = lines.filter { $0.contains("identifier") }.prefix(20)
            print("TREE-DIAG first-identifiers=\(anyIds)")
        }
        XCTAssertTrue(treat.waitForExistence(timeout: 10), "the fixture peer's gift-treat row is missing")
        XCTAssertTrue(anyElement("gift-emotion-fixture").exists, "the gift-emotion chip is missing")
        let padSend = anyElement("pad-send-fixture")
        XCTAssertTrue(padSend.waitForExistence(timeout: 10), "the pad-send chip never rendered (FE-1)")
        treat.tap()
        XCTAssertTrue(
            app.staticTexts["peers-title"].waitForExistence(timeout: 5),
            "tapping a gift took the sheet down"
        )
        padSend.tap()
        XCTAssertEqual(
            padSend.label, "Driving",
            "tapping pad-send did not start the pad"
        )
        app.buttons["peers-close"].tap()
        closeMore()
    }

    /// The day rows the core publishes (per-day metres/powered/rolls) must
    /// reach the duck sheet — the data loaded since batch six but no view
    /// consumed it (FE-3). The fixture pins two synthetic rows; the view
    /// shows them verbatim and never invents numbers.
    func testDayRowsShowInTheDuckSheet() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        app.terminate()
        app.launchArguments += ["-duck.dayFixture", "YES"]
        app.launch()
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared on the relaunch"
        )
        let timeButton = app.buttons["duck-time"]
        XCTAssertTrue(timeButton.waitForExistence(timeout: 10), "the time rail has no Time button")
        timeButton.tap()
        XCTAssertTrue(
            app.staticTexts["sheet-title"].waitForExistence(timeout: 10),
            "the duck sheet did not open"
        )
        let rows = app.staticTexts["day-rows"]
        // The life card sits below the medium detent's fold; existence alone
        // would pass on an unreachable element, so scroll it into view.
        bringIntoView(rows, scroll: app.scrollViews.firstMatch)
        XCTAssertTrue(rows.waitForExistence(timeout: 10), "the day rows never reached the duck sheet (FE-3)")
        XCTAssertTrue(
            rows.label.contains("2026-11-15"),
            "the day rows lost the newest day: \(rows.label)"
        )
        app.buttons["sheet-close"].tap()
    }

    /// The Path Painter: the mode opens from the More drawer, and with
    /// nothing drawn Go must exist but wait for a route with two real steps.
    func testPathModeOpensWithGoWaiting() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        let ready = waitForLabel(["walk", "stand"], timeout: 180)
        XCTAssertTrue(
            ["walk", "stand"].contains(ready),
            "the 50 Hz loop never drove the duck: label=\(ready)"
        )

        // One tap into the stage-as-canvas: the drawer's Path row (B4 §2).
        openMore()
        let pathRow = app.buttons["more-path"]
        XCTAssertTrue(pathRow.waitForExistence(timeout: 10), "the drawer has no Path row")
        pathRow.tap()

        let go = app.buttons["path-go"]
        XCTAssertTrue(go.waitForExistence(timeout: 10), "path mode has no Go chip")
        XCTAssertFalse(go.isEnabled, "Go is enabled with nothing drawn")
        XCTAssertTrue(
            app.buttons["path-clear"].waitForExistence(timeout: 5),
            "path mode has no Clear chip"
        )
        // Nothing is walking, so no step chip may be on the stage either.
        XCTAssertFalse(
            app.staticTexts["path-progress"].exists,
            "a step chip appeared with no route"
        )
    }

    /// The B1 rule, asserted where it can regress: the live first screen
    /// speaks human words. No protocol state token, no `t <number>` tick, no
    /// percentage in the mood line, and a `kick_left` verdict without `_`.
    func testFirstScreenSpeaksHuman() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading\n\(app.debugDescription)"
        )
        let ready = waitForLabel(["walk", "stand"], timeout: 180)
        XCTAssertTrue(
            ["walk", "stand"].contains(ready),
            "the 50 Hz loop never drove the duck: label=\(ready)"
        )

        // The tick belongs to the time machine, not the first screen.
        let tickTexts = app.staticTexts.matching(
            NSPredicate(format: "label MATCHES %@", "t [0-9]+")
        ).count
        XCTAssertEqual(tickTexts, 0, "a raw tick is on the first screen")

        // The mood capsule says how it feels, never a percentage.
        let mood = app.staticTexts["mood-pill"]
        XCTAssertTrue(mood.waitForExistence(timeout: 20), "the mood capsule never appeared")
        XCTAssertFalse(mood.label.contains("%"), "the mood line still carries a percentage: \(mood.label)")

        // The B4 budget: seven tappable controls on the first screen —
        // four verbs, More, and the two time-rail buttons.
        let tappable = app.buttons.allElementsBoundByIndex.filter { $0.exists && $0.isHittable }
        XCTAssertLessThanOrEqual(
            tappable.count, 7,
            "the first screen has \(tappable.count) tappable controls"
        )

        // The daily goals live in the More drawer now, one tap from the stage.
        openMore()
        XCTAssertTrue(
            app.buttons["more-quests"].waitForExistence(timeout: 5),
            "the drawer has no Daily quests row"
        )
        XCTAssertTrue(
            app.buttons["more-diary"].exists,
            "the drawer has no Diary row"
        )
        XCTAssertTrue(
            app.buttons["more-postcards"].exists,
            "the drawer has no Postcards row"
        )
        XCTAssertTrue(
            app.buttons["more-dex"].exists,
            "the drawer has no Mood book row"
        )
        closeMore()

        // A wire skill name must never reach the stage. `kick_left` is the
        // case with an underscore the old bar printed verbatim.
        try pickSkill("kick_left")
        let verdict = app.staticTexts["duck-last-skill"]
        XCTAssertTrue(verdict.waitForExistence(timeout: 20), "the kick never reached the core")
        XCTAssertFalse(
            verdict.label.contains("_"),
            "the first screen shows a raw skill name: \(verdict.label)"
        )
        XCTAssertFalse(
            labelElement().label.contains("_"),
            "the first screen shows a raw state token: \(labelElement().label)"
        )
    }

    /// The floor props (2026-11-25): a tap on the ball asks the duck to
    /// play, and it answers with its own real verb. The tap coordinates are
    /// the prop zone in stage fractions (StagePropsLayout), not a fixed
    /// element: the props are scene, not chrome, so there is no accessibility
    /// node behind them — the move itself is the evidence. The verdict is
    /// `duck-last-skill`, which the shell only raises when the core accepted
    /// the verb (`trigger` sets it on a non-zero start), so a refused kick
    /// cannot read as a pass.
    func testTheBallTapStartsARealKick() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)

        // The prop zone is a fraction of the STAGE, not of the window: the
        // scene carries the "Duck stage" label, so tap through its own
        // coordinate space. (A window fraction would land on the rail.)
        let stage = app.descendants(matching: .any)
            .matching(NSPredicate(format: "label == %@", "Duck stage"))
            .firstMatch
        let ball = stage.exists
            ? stage.coordinate(withNormalizedOffset: CGVector(dx: 0.14, dy: 0.62))
            : app.coordinate(withNormalizedOffset: CGVector(dx: 0.14, dy: 0.62))
        ball.tap()

        let verdict = app.staticTexts["duck-last-skill"]
        var kicked = false
        let deadline = Date().addingTimeInterval(20)
        while Date() < deadline {
            if verdict.exists, verdict.label.lowercased().contains("kick") {
                kicked = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(kicked, "tapping the ball never started a real kick")
        XCTAssertFalse(
            verdict.label.contains("_"),
            "the verdict shows a raw wire name: \(verdict.label)"
        )

        // The hoop below the ball: a tap asks for the official roll, and the
        // top bar's verdict is the same accepted path.
        usleep(1_500_000) // let the kick finish; a busy scheduler would refuse
        let hoop = stage.exists
            ? stage.coordinate(withNormalizedOffset: CGVector(dx: 0.14, dy: 0.76))
            : app.coordinate(withNormalizedOffset: CGVector(dx: 0.14, dy: 0.76))
        hoop.tap()
        var rolled = false
        let rollDeadline = Date().addingTimeInterval(20)
        while Date() < rollDeadline {
            // English keeps the protocol word ("roulade"); the point is that
            // the verdict is the roll, not still the kick.
            let label = verdict.exists ? verdict.label.lowercased() : ""
            if label.contains("roulade") || label.contains("roll") {
                rolled = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(rolled, "tapping the hoop never started a real roll")

        // The mirror's faces: each accepted tap makes a different official
        // emotion (curious, then laugh). One at a time — the core drops a
        // request while another plays. The core drops a request that lands while the roll's timeline is
        // still playing, and a slow runner can stretch that timeline past
        // the fixed 1 s wait. So the mirror is asked until the verdict
        // answers: a refused tap is retried at 2 s, the same ask-until-
        // taken shape the shell's own chips use. The failure names what
        // the verdict showed, so the next red is read, not guessed at.
        let mirror = stage.exists
            ? stage.coordinate(withNormalizedOffset: CGVector(dx: 0.86, dy: 0.76))
            : app.coordinate(withNormalizedOffset: CGVector(dx: 0.86, dy: 0.76))
        var curious = false
        var mirrorLast = ""
        let curiousDeadline = Date().addingTimeInterval(30)
        while Date() < curiousDeadline {
            let label = verdict.exists ? verdict.label.lowercased() : ""
            mirrorLast = label
            if label.contains("curious") { curious = true; break }
            mirror.tap()
            usleep(2_000_000)
        }
        XCTAssertTrue(
            curious,
            "the mirror never made the duck curious (verdict: \(mirrorLast))"
        )

        // The second face: the verdict KEEPS the old label after a timeline
        // ends (lastSkill is what the core last took), so "no longer
        // curious" is not a signal the body is free. The mirror is asked
        // on the same ask-until-taken shape: a tap that lands while the
        // curious timeline still plays is dropped by the core.
        //
        // The retry stops the moment the verdict says something else: a
        // rejected tap does not advance the mirror's face sequence
        // (mirrorFaceDone only runs on an accepted one), but an ACCEPTED
        // one does - so a blind retry would walk the faces past laugh and
        // the verdict would never show it. The tap is re-sent only while
        // the verdict still says curious, which is the one state that
        // means "the laugh was never taken".
        var laughed = false
        var laughLast = ""
        let laughDeadline = Date().addingTimeInterval(30)
        while Date() < laughDeadline {
            let label = verdict.exists ? verdict.label.lowercased() : ""
            laughLast = label
            if label.contains("laugh") { laughed = true; break }
            if !label.contains("curious") { break }
            mirror.tap()
            usleep(2_000_000)
        }
        XCTAssertTrue(
            laughed,
            "the second mirror tap never made the duck laugh (verdict: \(laughLast))"
        )
    }

    /// The five small games (2026-11-25) are inline on Play more. This walks
    /// the sheet top to bottom and proves each one is wired to a real verb or
    /// a real state field: the rally taps kick, the charade performs a mood
    /// and opens the guess, the freeze banner follows the duck's timeline,
    /// the today card answers from the day facts, and Sound Simon starts
    /// listening. The deeper core proofs live in the Android smoke.
    func testTheFiveSmallGamesAreWired() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)
        app.buttons["duck-more"].tap()
        let playMore = app.buttons["more-playmore"]
        XCTAssertTrue(playMore.waitForExistence(timeout: 10), "the Play-more row is missing")
        playMore.tap()

        func scrollTo(_ id: String, swipes: Int = 24) -> XCUIElement {
            let element = anyElement(id)
            var n = 0
            while !(element.exists && element.isHittable) && n < swipes {
                app.swipeUp()
                n += 1
            }
            return element
        }

        // 左右开弓: the first correct-foot tap starts a real kick.
        let rallyStart = scrollTo("rally-start")
        XCTAssertTrue(rallyStart.exists && rallyStart.isHittable, "no Kick rally start")
        rallyStart.tap()
        let rallyLeft = anyElement("rally-left")
        XCTAssertTrue(rallyLeft.exists && rallyLeft.isHittable, "no Kick rally left chip")
        rallyLeft.tap()
        let verdict = app.staticTexts["duck-last-skill"]
        var kicked = false
        let kickDeadline = Date().addingTimeInterval(15)
        while Date() < kickDeadline {
            if verdict.exists, verdict.label.lowercased().contains("kick") {
                kicked = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(kicked, "the kick rally chip never started a real kick")

        // 情绪哑剧: starting performs a mood and then opens the guess.
        let charadeStart = scrollTo("charade-start")
        XCTAssertTrue(charadeStart.exists && charadeStart.isHittable, "no Mood charade start")
        charadeStart.tap()
        let charadeStatus = anyElement("charade-status")
        var guessing = false
        let charadeDeadline = Date().addingTimeInterval(20)
        while Date() < charadeDeadline {
            if charadeStatus.exists, charadeStatus.label == "Which mood is it?" {
                guessing = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(guessing, "the mood charade never reached the guess (status: \(charadeStatus.label))")

        // 表情木头人: the banner follows the duck's own timeline.
        let freezeStart = scrollTo("freeze-start")
        XCTAssertTrue(freezeStart.exists && freezeStart.isHittable, "no Mood freeze start")
        freezeStart.tap()
        let banner = anyElement("freeze-banner")
        var called = false
        let freezeDeadline = Date().addingTimeInterval(15)
        while Date() < freezeDeadline {
            if banner.exists, banner.label == "Dance!" || banner.label == "Freeze!" {
                called = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(called, "the mood freeze never called a round (banner: \(banner.label))")

        // 它今天有没有: the card answers with a real day fact.
        let todayWalk = scrollTo("today-walk")
        XCTAssertTrue(todayWalk.exists && todayWalk.isHittable, "no today-walk chip")
        todayWalk.tap()
        let fact = anyElement("today-fact")
        var answered = false
        let todayDeadline = Date().addingTimeInterval(10)
        while Date() < todayDeadline {
            if fact.exists, fact.label.contains("Today:") {
                answered = true
                break
            }
            usleep(200_000)
        }
        // Three failure modes, three messages, all still failing: the card
        // answered (pass), the card said it could not reach the record
        // (the duck's own honesty), and the card stayed blank. Guessing
        // between them is what made the next run hard to read.
        XCTAssertTrue(
            answered,
            "the today card never answered with a fact "
                + "(label: \(fact.exists ? fact.label : "no today-fact element"))"
        )

        // 声音指挥官: with the room microphone off — its default — the game
        // must say so and offer the switch instead of waiting in silence for
        // a clap nothing can hear. The switch's own chip proves the mic is
        // off, so a failure here says which of the two went wrong.
        let micChip = scrollTo("sound-mic-on")
        XCTAssertTrue(micChip.exists, "Sound Simon offers no way to switch the mic on")
        let soundClap = scrollTo("sound-clap")
        XCTAssertTrue(soundClap.exists && soundClap.isHittable, "no sound-clap chip")
        soundClap.tap()
        let soundStatus = anyElement("soundgame-status")
        var explained = false
        let soundDeadline = Date().addingTimeInterval(5)
        while Date() < soundDeadline {
            if soundStatus.exists, soundStatus.label == "Turn the room microphone on first" {
                explained = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(explained, "Sound Simon did not explain the microphone is off")
    }

    /// The seven more games (2026-11-26), in sheet order after the five:
    /// reverse command, follow the pose, red light, fast-forward day, find it,
    /// little ledger and the whisper. Each section must be reachable and its
    /// first control live; the deep core proofs live in the Android smoke.
    func testTheSevenMoreGamesAreWired() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)
        app.buttons["duck-more"].tap()
        let playMore = app.buttons["more-playmore"]
        XCTAssertTrue(playMore.waitForExistence(timeout: 10), "the Play-more row is missing")
        playMore.tap()

        func scrollTo(_ id: String, swipes: Int = 40) -> XCUIElement {
            let element = anyElement(id)
            var n = 0
            while !(element.exists && element.isHittable) && n < swipes {
                app.swipeUp()
                n += 1
            }
            return element
        }

        let reverse = scrollTo("reverse-sad")
        XCTAssertTrue(reverse.exists && reverse.isHittable, "reverse command is missing")
        reverse.tap()
        XCTAssertTrue(anyElement("reverse-status").exists, "reverse status is missing")

        let posture = scrollTo("posture-sit")
        XCTAssertTrue(posture.exists && posture.isHittable, "posture mirror is missing")
        posture.tap()
        XCTAssertTrue(anyElement("posture-status").exists, "posture status is missing")

        let green = scrollTo("light-green")
        XCTAssertTrue(green.exists && green.isHittable, "red light game is missing")
        green.tap()
        XCTAssertEqual(anyElement("light-status").label, "Green!", "green light status")
        let red = anyElement("light-red")
        red.tap()
        XCTAssertEqual(anyElement("light-status").label, "Red!", "red light status")

        let fast = scrollTo("fast-toggle")
        XCTAssertTrue(fast.exists && fast.isHittable, "fast-forward toggle is missing")
        fast.tap()
        XCTAssertEqual(anyElement("fast-status").label, "60× running", "fast-forward status")
        fast.tap()

        let find = scrollTo("find-head")
        XCTAssertTrue(find.exists && find.isHittable, "find-it game is missing")
        find.tap()
        XCTAssertTrue(anyElement("find-status").exists, "find status is missing")

        let ledger = scrollTo("ledger-read")
        XCTAssertTrue(ledger.exists && ledger.isHittable, "little ledger is missing")
        ledger.tap()
        var fact = false
        let factDeadline = Date().addingTimeInterval(10)
        while Date() < factDeadline {
            if anyElement("ledger-line").exists, anyElement("ledger-line").label.contains("Walked") {
                fact = true
                break
            }
            usleep(200_000)
        }
        XCTAssertTrue(fact, "little ledger never read a fact")

        let whisper = scrollTo("whisper-start")
        XCTAssertTrue(whisper.exists && whisper.isHittable, "whisper game is missing")
        whisper.tap()
        XCTAssertEqual(anyElement("whisper-status").label, "What did it say?", "whisper status")
    }

    /// The game cards name the today-quest their real actions move, straight
    /// from /state.quests. The board is posted in the core's own blueprint
    /// shape, then the note is read on the card it belongs to — no local
    /// copy and no invented progress.
    func testTheGameCardsNameTodaysQuest() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)
        postQuestBoardForGameCards()
        usleep(2_500_000) // one /state poll

        app.buttons["duck-more"].tap()
        let playMore = app.buttons["more-playmore"]
        XCTAssertTrue(playMore.waitForExistence(timeout: 10), "the Play-more row is missing")
        playMore.tap()

        func scrollTo(_ id: String, swipes: Int = 40) -> XCUIElement {
            let element = anyElement(id)
            var n = 0
            while n < swipes {
                if element.exists && element.frame.height > 0,
                   app.frame.intersects(element.frame) {
                    return element
                }
                app.swipeUp()
                n += 1
            }
            return element
        }

        // The three cards whose real counters the posted board names.
        let kickNote = scrollTo("quest-note-kick-rally")
        XCTAssertTrue(kickNote.exists, "the kick-rally card shows no quest note")
        XCTAssertEqual(kickNote.label, "Goal: Do 2 moves", "the kick-rally note reads \(kickNote.label)")

        let charadeNote = scrollTo("quest-note-mood-charade")
        XCTAssertTrue(charadeNote.exists, "the mood-charade card shows no quest note")
        XCTAssertEqual(charadeNote.label, "Goal: Show 2 moods", "the charade note reads \(charadeNote.label)")

        let soundNote = scrollTo("quest-note-sound-simon")
        XCTAssertTrue(soundNote.exists, "the sound-simon card shows no quest note")
        XCTAssertEqual(soundNote.label, "Goal: Clap twice", "the sound note reads \(soundNote.label)")
    }

    /// The dance studio records a real prop verb. While recording, a block
    /// tap is a real ground pick; the strip carries its label (no quick tile
    /// offers it), and Play replays the same verb, counted by the vet book.
    func testTheDanceRecordsAPropVerb() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)

        openDanceStudio()
        let record = anyElement("dance-record")
        XCTAssertTrue(record.waitForExistence(timeout: 10), "the dance sheet has no Record chip")
        record.tap()
        XCTAssertEqual(record.label, "Stop recording", "the Record chip did not start recording")
        anyElement("dance-close").tap()
        // Closing the studio returns to the drawer; close it to reach the stage.
        let moreClose = app.buttons["more-close"]
        XCTAssertTrue(moreClose.waitForExistence(timeout: 6), "the drawer did not return")
        moreClose.tap()
        usleep(500_000)

        let stage = app.descendants(matching: .any)
            .matching(NSPredicate(format: "label == %@", "Duck stage"))
            .firstMatch
        let block = stage.exists
            ? stage.coordinate(withNormalizedOffset: CGVector(dx: 0.86, dy: 0.62))
            : app.coordinate(withNormalizedOffset: CGVector(dx: 0.86, dy: 0.62))
        let picksBefore = groundPicks()
        var picked = false
        for _ in 0..<3 {
            block.tap()
            let deadline = Date().addingTimeInterval(10)
            while Date() < deadline {
                if groundPicks() > picksBefore { picked = true; break }
                usleep(300_000)
            }
            if picked { break }
            usleep(2_000_000)
        }
        XCTAssertTrue(picked, "the block tap never started a real ground pick")

        openDanceStudio()
        let step = app.staticTexts["ground pick"]
        XCTAssertTrue(step.waitForExistence(timeout: 10), "the recorded pick is not in the strip")
        let play = anyElement("dance-play")
        var replayed = false
        // A refused verb is possible while the duck's own timeline plays;
        // the strip keeps the step, so Play is tried again rather than
        // reading one refusal as a broken recorder.
        for _ in 0..<3 {
            let picksPlayed = groundPicks()
            play.tap()
            let playDeadline = Date().addingTimeInterval(8)
            while Date() < playDeadline {
                if groundPicks() > picksPlayed { replayed = true; break }
                usleep(300_000)
            }
            if replayed { break }
            usleep(2_000_000)
        }
        XCTAssertTrue(replayed, "the dance playback never replayed the recorded pick")
        anyElement("dance-close").tap()
        if app.buttons["more-close"].exists { app.buttons["more-close"].tap() }
    }

    /// The last little sounds before the doze: a coo at a derived idle of
    /// 600 s, a chirp at 690 s, neither touching care. The 720 s doze still
    /// arrives on time, and a hand resets the beats.
    func testTheLastLittleSoundsBeforeItDozes() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)

        func state() -> [String: Any]? {
            guard let data = try? Data(contentsOf: URL(string: "http://127.0.0.1:8765/state")!)
            else { return nil }
            return try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        }
        func post(_ path: String, _ body: [String: Any]) {
            var request = URLRequest(url: URL(string: "http://127.0.0.1:8765\(path)")!)
            request.httpMethod = "POST"
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.timeoutInterval = 5
            request.httpBody = try? JSONSerialization.data(withJSONObject: body)
            let done = DispatchSemaphore(value: 0)
            URLSession.shared.dataTask(with: request) { _, _, _ in done.signal() }.resume()
            _ = done.wait(timeout: .now() + 5)
        }

        // The core reads last_touch as an unsigned number: a jump larger
        // than the tick itself would go negative and be ignored. The
        // simulator can tick well below 50 Hz under load, so the clock's
        // speed is chosen from the tick that really arrived, and the jump is
        // re-established until the cue fires (a stray heard sound is real
        // attention and resets the clock).
        // Both jumps have to fit under the tick: the core reads `last_touch`
        // as an unsigned number, so a jump larger than the tick is negative
        // and ignored. The largest jump at 10× is 3450 (the 690 s chirp), so
        // the tick has to clear that, not merely the 3000 of the 600 s coo.
        var tick = 0
        let tickDeadline = Date().addingTimeInterval(240)
        while Date() < tickDeadline {
            tick = (state()?["tick"] as? Int) ?? 0
            if tick >= 3600 { break }
            usleep(500_000)
        }
        XCTAssertGreaterThanOrEqual(tick, 3600, "the core tick stayed too small for the jump")
        // 10x: 600 care-seconds = 3000 ticks, 690 = 3450. At 6x the marks
        // are 5000/5750, which needs a tick this runner may not reach.
        let scale: Double = tick >= 6000 ? 6 : 10
        let cooJump = Int(30000 / scale)
        let chirpJump = Int(34500 / scale)
        post("/care", ["care": [
            "hunger": 0.4, "mood": 0.3, "bond": 0.4,
            "asleep": false, "last_touch": tick,
        ]])
        usleep(1_500_000) // one poll at 1x resets the per-spell beats
        post("/config", ["care_time_scale": scale])
        usleep(400_000)
        var cooed = false
        var touched0: Int?
        for _ in 0..<30 {
            guard let now = state()?["tick"] as? Int else {
                usleep(400_000)
                continue
            }
            let posted = now - cooJump
            post("/care", ["care": [
                "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                "asleep": false, "last_touch": posted,
            ]])
            if let s = state(), let sound = s["last_sound"] as? String, sound == "coo" {
                cooed = true
                // /care is a queued intent: the state read above can still
                // carry the previous jump. Wait until the core has taken this
                // one, then this is the clock the settling sound must not
                // move.
                for _ in 0..<20 {
                    if let lt = (state()?["care"] as? [String: Any])?["last_touch"] as? Int,
                       lt == posted {
                        touched0 = lt
                        break
                    }
                    usleep(200_000)
                }
                break
            }
            usleep(500_000)
        }
        XCTAssertTrue(cooed, "the idle duck never made its settling coo")
        XCTAssertNotNil(touched0, "the care clock never took the coo's clock jump")
        usleep(1_500_000)
        if let touched1 = (state()?["care"] as? [String: Any])?["last_touch"] as? Int,
           let touched0 {
            XCTAssertEqual(touched0, touched1, "the settling sound reset the doze clock")
        }

        // The quieter chirp at 690 s: move only the clock, not the duck.
        var chirped = false
        for _ in 0..<20 {
            guard let now = state()?["tick"] as? Int else {
                usleep(400_000)
                continue
            }
            post("/care", ["care": [
                "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                "asleep": false, "last_touch": now - chirpJump,
            ]])
            if let sound = state()?["last_sound"] as? String, sound == "chirp" {
                chirped = true
                break
            }
            usleep(500_000)
        }
        XCTAssertTrue(chirped, "the idle duck never made its pre-doze chirp")

        var asleep = false
        for _ in 0..<10 {
            guard let now = state()?["tick"] as? Int else {
                usleep(400_000)
                continue
            }
            post("/care", ["care": [
                "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                "asleep": false, "last_touch": now - chirpJump,
            ]])
            post("/config", ["care_time_scale": 200])
            for _ in 0..<8 {
                if let care = state()?["care"] as? [String: Any], care["asleep"] as? Bool == true {
                    asleep = true
                    break
                }
                usleep(300_000)
            }
            if asleep { break }
        }
        post("/config", ["care_time_scale": 1])
        post("/pet", [:])
        XCTAssertTrue(asleep, "the duck did not doze on schedule after the settling sounds")
    }

    /// The block editor groups the five floor props as one-tap actions. The
    /// pick writes an existing action/value pair (the vocabulary is
    /// unit-tested); Add proves the editor posts the block the pick set.
    func testTheBlockEditorGroupsTheProps() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)
        app.buttons["duck-more"].tap()
        let row = app.buttons["more-blocks"]
        XCTAssertTrue(row.waitForExistence(timeout: 10), "the Blocks row is missing")
        row.tap()
        XCTAssertTrue(
            app.staticTexts["rules-title"].waitForExistence(timeout: 10),
            "the block editor did not open"
        )

        func scrollTo(_ id: String, swipes: Int = 30) -> XCUIElement {
            let element = anyElement(id)
            var n = 0
            while n < swipes {
                if element.exists && element.frame.height > 0,
                   app.frame.intersects(element.frame) {
                    return element
                }
                app.swipeUp()
                n += 1
            }
            return element
        }
        let ball = scrollTo("rule-prop-ball")
        XCTAssertTrue(ball.exists && ball.isHittable, "the prop group is missing from the editor")
        // The row scrolls sideways; the off-screen chips still have to exist.
        for id in ["rule-prop-hoop", "rule-prop-block", "rule-prop-cushion", "rule-prop-mirror"] {
            XCTAssertTrue(anyElement(id).exists, "\(id) is missing")
        }
        ball.tap()
        let add = scrollTo("rule-add")
        XCTAssertTrue(add.exists, "the Add block button is missing")
        add.tap()
        XCTAssertTrue(
            anyElement("rule-0").waitForExistence(timeout: 8),
            "the prop pick did not add a block"
        )
        app.buttons["rules-close"].tap()
    }

    /// A long idle (240 care-seconds, scaled like the doze clock) earns one
    /// three-beat show: roulade, curious, kick_left, in that order, with the
    /// self-play switch on. The counters are the core's own.
    func testTheDuckPutsOnAShow() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)
        let chip = anyElement("stage-self-play")
        XCTAssertTrue(chip.waitForExistence(timeout: 10), "the self-play chip is missing")
        func waitForValue(_ want: String, timeout: TimeInterval) -> Bool {
            let deadline = Date().addingTimeInterval(timeout)
            while Date() < deadline {
                if (chip.value as? String) == want { return true }
                usleep(100_000)
            }
            return false
        }
        // Start from off: the self-play test leaves it off, but a reused
        // simulator may carry a different state.
        if (chip.value as? String) == "on" {
            chip.tap()
            XCTAssertTrue(waitForValue("off", timeout: 5), "the switch did not turn off")
        }

        func state() -> [String: Any]? {
            guard let data = try? Data(contentsOf: URL(string: "http://127.0.0.1:8765/state")!)
            else { return nil }
            return try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        }
        func post(_ path: String, _ body: [String: Any]) {
            var request = URLRequest(url: URL(string: "http://127.0.0.1:8765\(path)")!)
            request.httpMethod = "POST"
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.timeoutInterval = 5
            request.httpBody = try? JSONSerialization.data(withJSONObject: body)
            let done = DispatchSemaphore(value: 0)
            URLSession.shared.dataTask(with: request) { _, _, _ in done.signal() }.resume()
            _ = done.wait(timeout: .now() + 5)
        }
        func skill(_ name: String) -> Int {
            ((state()?["life"] as? [String: Any])?["skills"] as? [String: Any])?[name] as? Int ?? 0
        }
        func emotion(_ name: String) -> Int {
            ((state()?["life"] as? [String: Any])?["emotions"] as? [String: Any])?[name] as? Int ?? 0
        }

        // The switch stays off while the clock is prepared: no ordinary
        // self-play beat can run, so the first beat after it goes on is the
        // show's own. Wait for a tick the 1250-tick jump fits.
        var tick = 0
        let tickDeadline = Date().addingTimeInterval(120)
        while Date() < tickDeadline {
            tick = (state()?["tick"] as? Int) ?? 0
            if tick >= 1300 { break }
            usleep(500_000)
        }
        XCTAssertGreaterThanOrEqual(tick, 1300, "the core tick stayed too small for the show")
        post("/config", ["care_time_scale": 10])
        // Arm the clock (published 25 s x 10 = 250 care-seconds) and let the
        // 1250-tick cooldown expire while the switch is still off.
        let armDeadline = Date().addingTimeInterval(26)
        while Date() < armDeadline {
            if let now = state()?["tick"] as? Int {
                post("/care", ["care": [
                    "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                    "asleep": false, "last_touch": now - 1250,
                ]])
            }
            usleep(1_000_000)
        }
        let armedWhy = { () -> String in
            guard let s = state() else { return "state unreadable" }
            let care = s["care"] as? [String: Any]
            return "idle=\(care?["idle_s"] ?? "?") scale=\(s["care_time_scale"] ?? "?")"
        }()
        XCTAssertTrue(
            (state()?["care_time_scale"] as? Double ?? 0) == 10
                && ((state()?["care"] as? [String: Any])?["idle_s"] as? Double ?? 0) >= 20,
            "the show clock never armed (\(armedWhy))"
        )
        print("SHOW-DIAG armed \(armedWhy) switch=\(chip.value ?? "?")")

        // The baselines come from the still-OFF duck: once the switch is on,
        // the app's 1 Hz poll can start the show before the next line runs,
        // and the first beat would land before its own baseline was read.
        let ro0 = skill("roulade"), cu0 = emotion("curious"), kl0 = skill("kick_left")
        // The duck's own idle ritual plays a mood every 30 s, and the core
        // refuses a new mood while one plays: a ritual mood landing on the
        // first beat is the show's one flake. The ritual is a real client
        // knob ("liveliness"); it is silenced before the show can start and
        // restored with the clock below.
        post("/config", ["idle_ritual_s": 0])
        chip.tap()
        XCTAssertTrue(waitForValue("on", timeout: 5), "the switch did not turn on for the show")
        var ro = false, cu = false, kl = false
        var roAt = 0, cuAt = 0, klAt = 0, step = 0
        var switchedOff = false
        let showDeadline = Date().addingTimeInterval(40)
        while Date() < showDeadline {
            step += 1
            if !ro, skill("roulade") > ro0 { ro = true; roAt = step }
            if !cu, emotion("curious") > cu0 { cu = true; cuAt = step }
            if !kl, skill("kick_left") > kl0 { kl = true; klAt = step }
            // The first accepted beat proves the show started. Turn the
            // switch off so no ordinary beat can add a fourth move; the
            // show's remaining beats are already scheduled.
            if !switchedOff, ro || cu {
                switchedOff = true
                if (chip.value as? String) == "on" { chip.tap() }
            }
            if ro && cu && kl { break }
            // Hold the clock at the show's idle in case a stray attention
            // reset it.
            if let now = state()?["tick"] as? Int {
                post("/care", ["care": [
                    "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                    "asleep": false, "last_touch": now - 1250,
                ]])
            }
            usleep(400_000)
        }
        if (chip.value as? String) == "on" { chip.tap() }
        post("/config", ["care_time_scale": 1])
        post("/config", ["idle_ritual_s": 30])
        post("/pet", [:])
        let missedWhy = { () -> String in
            guard let s = state() else { return "state unreadable" }
            let care = s["care"] as? [String: Any]
            let label = s["label"] as? String ?? "?"
            let emotionName = (s["emotion"] as? [String: Any])?["name"] as? String ?? "none"
            let idle = s["idle"] as? [String: Any]
            return "idle=\(care?["idle_s"] ?? "?") scale=\(s["care_time_scale"] ?? "?") label=\(label) emotion=\(emotionName) takeover=\(idle?["takeover"] ?? "?") asleep=\(care?["asleep"] ?? "?") carrying=\(s["carrying"] ?? "?") paused=\(s["paused"] ?? "?")"
        }()
        print("SHOW-DIAG beats ro=\(ro) cu=\(cu) kl=\(kl) at=\(roAt),\(cuAt),\(klAt) \(missedWhy)")
        XCTAssertTrue(ro && cu && kl, "the show missed a beat (roulade=\(ro) curious=\(cu) kick=\(kl); \(missedWhy))")
        print("SHOW-DIAG order \(roAt),\(cuAt),\(klAt)")
        XCTAssertTrue(
            roAt > 0 && roAt <= cuAt && cuAt <= klAt,
            "the beats came out of order (\(roAt), \(cuAt), \(klAt))"
        )
    }

    private func openDanceStudio() {
        app.buttons["duck-more"].tap()
        let row = app.buttons["more-dance"]
        XCTAssertTrue(row.waitForExistence(timeout: 10), "the Dance Studio row is missing")
        row.tap()
    }

    private func groundPicks() -> Int {
        guard let data = try? Data(contentsOf: URL(string: "http://127.0.0.1:8765/state")!),
              let state = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let life = state["life"] as? [String: Any],
              let picks = life["ground_picks"] as? Int else { return -1 }
        return picks
    }

    /// Post a three-quest board built from the core's own blueprint ids, so
    /// the notes are deterministic on any calendar day.
    private func postQuestBoardForGameCards() {
        guard let stateData = try? Data(contentsOf: URL(string: "http://127.0.0.1:8765/state")!),
              let state = try? JSONSerialization.jsonObject(with: stateData) as? [String: Any],
              let board = state["quests"] as? [String: Any],
              let day = board["day"] as? String, !day.isEmpty
        else {
            XCTFail("the core did not publish a quest day")
            return
        }
        var request = URLRequest(url: URL(string: "http://127.0.0.1:8765/quests/day")!)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.timeoutInterval = 5
        let body: [String: Any] = [
            "day": day,
            "board": [
                "day": day,
                "quests": [
                    ["id": "skills", "target": 2, "progress": 0.0, "done": false],
                    ["id": "moods", "target": 2, "progress": 0.0, "done": false],
                    ["id": "clap", "target": 2, "progress": 0.0, "done": false],
                ],
            ],
        ]
        request.httpBody = try? JSONSerialization.data(withJSONObject: body)
        let done = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: request) { _, _, _ in done.signal() }.resume()
        XCTAssertEqual(done.wait(timeout: .now() + 5), .success, "the quest board POST timed out")
    }

    /// The self-play switch (2026-11-25): turned on, an idle duck walks to a
    /// prop and plays with it on its own. The verdict line is the proof the
    /// core accepted the verb; it is empty at launch and no other tap
    /// happens here, so any skill appearing is the duck's own move.
    func testTheDuckPlaysOnItsOwnWhenAsked() throws {
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the status panel never appeared - the app did not get past loading"
        )
        _ = waitForLabel(["walk", "stand"], timeout: 180)
        let chip = anyElement("stage-self-play")
        XCTAssertTrue(chip.waitForExistence(timeout: 10), "the self-play chip is missing")
        // Start from off: a reused simulator may carry a switch from a run
        // that died before its own cleanup.
        if (chip.value as? String) == "on" {
            chip.tap()
            XCTAssertTrue(waitForValue("off", timeout: 5), "the switch did not turn off")
        }
        XCTAssertEqual(chip.value as? String, "off", "the switch must start off")

        // The duck only plays on its own when it has really been left alone
        // (a real /state idle: long enough and past the look-around's own
        // takeover), and the core's own tick only reaches that on its own
        // after minutes. The show test arms the same clock the same way:
        // speed the care clock up and hand the idle span back, then prove the
        // core really published the idle before the switch goes on.
        func state() -> [String: Any]? {
            guard let data = try? Data(contentsOf: URL(string: "http://127.0.0.1:8765/state")!)
            else { return nil }
            return try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        }
        func post(_ path: String, _ body: [String: Any]) {
            var request = URLRequest(url: URL(string: "http://127.0.0.1:8765\(path)")!)
            request.httpMethod = "POST"
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.timeoutInterval = 5
            request.httpBody = try? JSONSerialization.data(withJSONObject: body)
            let done = DispatchSemaphore(value: 0)
            URLSession.shared.dataTask(with: request) { _, _, _ in done.signal() }.resume()
            _ = done.wait(timeout: .now() + 5)
        }
        post("/config", ["care_time_scale": 10])
        // 1250 ticks back at 10x is 250 care-seconds: long enough for the
        // look-around's own takeover to ramp. The switch is still off, so
        // that long idle cannot start the show yet.
        var armed = false
        for _ in 0..<40 {
            guard let now = state()?["tick"] as? Int else {
                usleep(400_000)
                continue
            }
            post("/care", ["care": [
                "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                "asleep": false, "last_touch": now - 1250,
            ]])
            let takeover = (state()?["idle"] as? [String: Any])?["takeover"] as? Double ?? 0
            if takeover > 0.1 { armed = true; break }
            usleep(500_000)
        }
        XCTAssertTrue(armed, "the duck never reached its own idle to play from")

        // Now shorten the idle to 750 ticks (15 care-seconds, 150 scaled):
        // still past the self-play threshold (10 s) but BELOW the show's 240
        // scaled seconds. A 250 s idle would make the first beat the show,
        // and the show deliberately publishes no skill verdict - this test
        // is about the ordinary on-its-own play, which does.
        if let now = state()?["tick"] as? Int {
            post("/care", ["care": [
                "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                "asleep": false, "last_touch": now - 750,
            ]])
        }
        // The proof must be something only self-play can move. The idle
        // ritual plays moods of its own when the duck is left alone
        // (runtime.rs's ritual_names), so an emotion counter is not evidence:
        // it rose 15 times as "angry" in the run this test was fixed from.
        // Skills, ground picks and sits only move on a real accepted verb,
        // and the verdict names every prop but the block. Hold the clock so a
        // stray attention cannot un-arm the duck mid-wait (the care clock is
        // the duck's own time).
        func counters() -> [String: Int] {
            guard let s = state(), let life = s["life"] as? [String: Any] else { return [:] }
            var out: [String: Int] = [:]
            for (key, value) in (life["skills"] as? [String: Any]) ?? [:] {
                out["skill:\(key)"] = value as? Int ?? 0
            }
            out["picked"] = life["ground_picks"] as? Int ?? 0
            out["sat"] = life["sit_downs"] as? Int ?? 0
            return out
        }
        // The verdict is a primary signal: every prop but the block sets it.
        let verdict = app.staticTexts["duck-last-skill"]
        // Only a change counts: a verdict left over from earlier in this
        // session (or carried by a reused simulator) must not pass the test
        // by itself, exactly as a pre-existing counter must not.
        let verdictBefore = verdict.exists ? verdict.label : ""
        // The baselines come from the still-OFF duck: once the switch is on,
        // the app's 1 Hz poll can start a beat before the next line runs, and
        // that first beat would land before its own baseline was read.
        let before = counters()
        // Silence the duck's unprompted idle ritual for the window: it plays
        // its own moods when left alone (runtime.rs's ritual_names). The
        // ritual is a real client knob ("liveliness"), restored below.
        post("/config", ["idle_ritual_s": 0])
        chip.tap()
        XCTAssertTrue(waitForValue("on", timeout: 5), "the switch did not turn on")
        var played = false
        var playedWhat = "no counter moved"
        let deadline = Date().addingTimeInterval(90)
        while Date() < deadline {
            if verdict.exists, !verdict.label.isEmpty, verdict.label != verdictBefore {
                played = true
                playedWhat = "verdict \(verdict.label)"
                break
            }
            let now = counters()
            if let hit = now.first(where: { $0.value > (before[$0.key] ?? 0) }) {
                played = true
                playedWhat = "\(hit.key) \(before[hit.key] ?? 0) -> \(hit.value)"
                break
            }
            if let tick = state()?["tick"] as? Int {
                post("/care", ["care": [
                    "hunger": 0.4, "mood": 0.3, "bond": 0.4,
                    "asleep": false, "last_touch": tick - 750,
                ]])
            }
            usleep(200_000)
        }
        // Name the cause instead of leaving a bare red: which prop would have
        // been chosen, and which guard was closed at the end.
        let after = counters()
        let diag = { () -> String in
            let s = state()
            let care = s?["care"] as? [String: Any]
            let idle = s?["idle"] as? [String: Any]
            let scale = s?["care_time_scale"] ?? "?"
            let moved = after.filter { $0.value > (before[$0.key] ?? 0) }
            return "idle=\(care?["idle_s"] ?? "?") scale=\(scale)"
                + " takeover=\(idle?["takeover"] ?? "?")"
                + " label=\(s?["label"] ?? "?")"
                + " emotion=\(((s?["emotion"] as? [String: Any])?["name"]) ?? "none")"
                + " asleep=\(care?["asleep"] ?? "?")"
                + " paused=\(s?["paused"] ?? "?") carrying=\(s?["carrying"] ?? "?")"
                + " moved=\(moved)"
        }
        print("SELFPLAY-DIAG \(diag())")

        // Leave the switch off, the clock at its own speed and the duck
        // touched: the rest of the suite must see a still duck at 1x.
        if (chip.value as? String) == "on" {
            chip.tap()
            XCTAssertTrue(waitForValue("off", timeout: 5), "the switch did not turn off")
        }
        post("/config", ["care_time_scale": 1])
        post("/config", ["idle_ritual_s": 30])
        post("/pet", [:])
        XCTAssertTrue(
            played,
            "the duck never played on its own after the switch was on (\(playedWhat); \(diag()))"
        )
    }

    func waitForValue(_ want: String, timeout: TimeInterval) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            if (anyElement("stage-self-play").value as? String) == want { return true }
            usleep(100_000)
        }
        return false
    }

    /// A composed postcard in Chinese, for B4 §6.5. It sorts last (Z) so the
    /// newest card in the app container is this one; CI publishes it as the
    /// Chinese sample.
    func testZChinesePostcard() throws {
        app.terminate()
        app.launchArguments = ["-duck.language", "中文"]
        app.launch()
        XCTAssertTrue(
            labelElement().waitForExistence(timeout: 120),
            "the app did not get past loading"
        )
        openDirector()
        usleep(1_500_000)
        let shutter = app.buttons["duck-photo"]
        XCTAssertTrue(shutter.waitForExistence(timeout: 10), "no Director shutter")
        shutter.tap()
        XCTAssertTrue(
            app.staticTexts["postcard-caption"].waitForExistence(timeout: 15),
            "the Chinese postcard has no caption"
        )
        let keep = app.buttons["photo-keep"]
        XCTAssertTrue(keep.waitForExistence(timeout: 5), "no keep button")
        keep.tap()
        let kept = XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "label CONTAINS %@", "已收藏"),
            object: keep
        )
        XCTAssertEqual(
            XCTWaiter.wait(for: [kept], timeout: 10),
            .completed,
            "the Chinese postcard was not kept"
        )
    }

    /// The same duck, the wide composition: rotation must swap shells without
    /// losing the core, the controls or the skill path.
    func testLandscapeRoundTrip() throws {
        XCTAssertTrue(labelElement().waitForExistence(timeout: 120), "the status panel never appeared")
        let ready = waitForLabel(["walk", "stand"], timeout: 180)
        XCTAssertTrue(["walk", "stand"].contains(ready), "the loop never drove: label=\(ready)")

        XCUIDevice.shared.orientation = .landscapeLeft
        let deadline = Date().addingTimeInterval(10)
        while Date() < deadline && app.frame.width <= app.frame.height {
            usleep(100_000)
        }
        XCTAssertTrue(
            app.frame.width > app.frame.height,
            "rotation to landscape did not happen (\(app.frame))"
        )
        // Every load-bearing control exists in the wide shell too.
        // The wide shell still carries its own ⋯ menu this round (B4a is
        // portrait only), so the landscape keeps that entry.
        for id in ["duck-label", "duck-menu", "surface-toggle", "duck-time", "duck-skills", "duck-quack", "duck-grab"] {
            let element = app.buttons[id].exists ? app.buttons[id] : app.staticTexts[id]
            XCTAssertTrue(element.waitForExistence(timeout: 5), "\(id) missing in landscape")
        }
        try pickSkill("roulade")
        let verdict = app.staticTexts["duck-last-skill"]
        XCTAssertTrue(verdict.waitForExistence(timeout: 20), "the ring did not reach the core in landscape")
        XCTAssertEqual(verdict.label, "roulade")

        XCUIDevice.shared.orientation = .portrait
        let back = Date().addingTimeInterval(10)
        while Date() < back && app.frame.height <= app.frame.width {
            usleep(100_000)
        }
        let after = waitForLabel(["walk", "stand"], timeout: 30)
        XCTAssertTrue(["walk", "stand"].contains(after), "the duck stopped after rotating back: label=\(after)")
        XCTAssertTrue(app.buttons["duck-quack"].exists, "the portrait deck is missing after rotating back")
    }

    // MARK: - Voice

    /// The duck's voice is part of the product, not a UI decoration: the one
    /// audio session must be a category that reaches the speaker, and the
    /// quack must really reach AVAudioEngine. This is the regression the
    /// simulator otherwise hides: a play-and-record session without
    /// `.defaultToSpeaker` routes to the receiver on a phone, while the
    /// simulator keeps the speaker and CI stays green.
    func testTheDuckVoiceIsHeard() throws {
        // The product path: no microphone, so the session must be playback
        // (not ambient: the Ring/Silent switch would silence that).
        launchForVoice([
            "-mic_enabled", "NO",
            "-voice_commands_enabled", "NO",
        ])
        let ambient = waitForVoiceLine(timeout: 180)
        XCTAssertTrue(
            ambient.contains("cat=AVAudioSessionCategoryPlayback"),
            "playback-only audio is not a speaker-capable category: \(ambient)"
        )
        XCTAssertTrue(ambient.contains("mic=0"), "the microphone tap is unexpectedly live: \(ambient)")
        XCTAssertTrue(ambient.contains("active=1"), "the audio session is not active: \(ambient)")
        XCTAssertTrue(ambient.contains("engine=1"), "the audio engine is not running: \(ambient)")
        XCTAssertTrue(
            ambient.contains("recOpts=mixWithOthers,defaultToSpeaker"),
            "the record path lost .defaultToSpeaker (receiver routing): \(ambient)"
        )
        try assertQuackReachesTheEngine()

        // The regression path: what an enabled room mic or speech ear
        // creates at launch. CI cannot grant microphone permission, so the
        // DEBUG flag takes the same option list without an input tap.
        launchForVoice([
            "-mic_enabled", "NO",
            "-voice_commands_enabled", "NO",
            "-duck.voiceForceRecordPath", "YES",
        ])
        let record = waitForVoiceLine(timeout: 180)
        XCTAssertTrue(
            record.contains("cat=AVAudioSessionCategoryPlayAndRecord"),
            "the forced record path did not switch category: \(record)"
        )
        XCTAssertTrue(record.contains("forced=1"), "the forced record flag did not reach the voice: \(record)")
        XCTAssertTrue(
            record.contains("opts=mixWithOthers,defaultToSpeaker"),
            "play-and-record lost .defaultToSpeaker, so iOS routes to the receiver: \(record)"
        )
        XCTAssertTrue(record.contains("engine=1"), "the engine is not running in record mode: \(record)")
        XCTAssertTrue(record.contains("active=1"), "the session is not active in record mode: \(record)")
        try assertQuackReachesTheEngine()
    }

    /// The diary's speak channel: the system voice reading the real facts
    /// aloud, honestly labelled as the phone speaking FOR the duck (not the
    /// duck's own synth). A fresh install has no facts yet, so the button may
    /// not exist — the note always does, and a tap that happens must leave
    /// the sheet alive. The synthesizer itself is device-side; CI only proves
    /// the wiring.
    func testDiarySpeakChannelIsHonest() throws {
        openMore()
        let diaryRow = app.buttons["more-diary"]
        XCTAssertTrue(diaryRow.exists, "the drawer has no Diary row")
        diaryRow.tap()
        XCTAssertTrue(
            app.staticTexts["diary-title"].waitForExistence(timeout: 10),
            "the diary sheet did not open"
        )
        XCTAssertTrue(
            app.staticTexts["diary-speak-note"].waitForExistence(timeout: 10),
            "the diary never says the system voice speaks for the duck"
        )
        let speak = app.buttons["diary-speak"]
        if speak.exists {
            // A device with no voices finishes instantly, so whether the
            // button flipped is device-side and racy — the wiring assertion
            // is that a tap leaves the sheet alive and the note still honest.
            speak.tap()
            usleep(1_000_000)
            XCTAssertTrue(
                app.staticTexts["diary-title"].exists,
                "speaking took the diary sheet down"
            )
            XCTAssertTrue(
                app.staticTexts["diary-speak-note"].exists,
                "speaking took the honest label away"
            )
        }
        let close = app.buttons["diary-close"]
        XCTAssertTrue(close.waitForExistence(timeout: 5), "the diary has no close button")
        close.tap()
        closeMore()
    }

    /// B7: one route table, and a destination returns where it came from.
    /// The drawer's rows nest over the drawer; the instrument's secondary
    /// entries nest over the instrument. This pins the adapter behaviour the
    /// meeting said must not be deleted as "zombies" - and it is what makes
    /// "close the AI sheet and you are back in the instrument" true.
    func testRouteTableReturnsToThePresentingSheet() throws {
        openMore()
        let collectionRow = app.buttons["more-dex"]
        XCTAssertTrue(
            collectionRow.waitForExistence(timeout: 5),
            "the drawer has no collection row"
        )
        collectionRow.tap()
        XCTAssertTrue(
            app.staticTexts["collection-title"].waitForExistence(timeout: 10),
            "the collection sheet did not open from the drawer"
        )
        app.buttons["collection-close"].tap()
        XCTAssertTrue(
            app.staticTexts["more-title"].waitForExistence(timeout: 10),
            "closing the collection did not return to the drawer"
        )
        closeMore()

        let time = app.buttons["duck-time"]
        XCTAssertTrue(time.waitForExistence(timeout: 10), "the time button is missing")
        time.tap()
        XCTAssertTrue(
            app.staticTexts["sheet-title"].waitForExistence(timeout: 10),
            "the instrument did not open"
        )
        let collectionOpen = app.buttons["collection-open"]
        bringIntoView(collectionOpen, scroll: app.scrollViews.firstMatch)
        XCTAssertTrue(collectionOpen.exists, "the instrument has no collection entry")
        collectionOpen.tap()
        XCTAssertTrue(
            app.staticTexts["collection-title"].waitForExistence(timeout: 10),
            "the collection sheet did not open from the instrument"
        )
        app.buttons["collection-close"].tap()
        XCTAssertTrue(
            app.staticTexts["sheet-title"].waitForExistence(timeout: 10),
            "closing the collection did not return to the instrument"
        )
        app.buttons["sheet-close"].tap()
    }

    /// Relaunch with the voice diagnostics open and the given argument-domain
    /// overrides. The overrides keep a persisted mic toggle from an earlier
    /// test out of this one.
    private func launchForVoice(_ extra: [String]) {
        app.terminate()
        app.launchArguments = ["-duck.language", "EN", "-duck.voiceDiagnostics", "YES"] + extra
        app.launch()
    }

    private func voiceStateElement() -> XCUIElement {
        // Any element type: SwiftUI may expose the labelled Text as a static
        // text or as a container, and the test cares about the id.
        app.descendants(matching: .any)["duck-voice-state"].firstMatch
    }

    /// The diagnostic line arrives only after the core is up (seconds on a
    /// loaded CI simulator); poll rather than sleeping once.
    private func waitForVoiceLine(timeout: TimeInterval) -> String {
        let element = voiceStateElement()
        let deadline = Date().addingTimeInterval(timeout)
        var line = ""
        while Date() < deadline {
            if element.exists {
                line = element.label
                if line.contains("ready=1") { return line }
            }
            usleep(200_000)
        }
        return line
    }

    private func voiceField(_ key: String, in line: String) -> String {
        for part in line.split(separator: " ") {
            if part.hasPrefix(key + "=") {
                return String(part.dropFirst(key.count + 1))
            }
        }
        return ""
    }

    /// Tap the quack button and prove the PCM reached `scheduleBuffer`: the
    /// core queue alone is not a spoken duck.
    private func assertQuackReachesTheEngine() throws {
        let quack = app.buttons["duck-quack"]
        XCTAssertTrue(quack.waitForExistence(timeout: 30), "the quack button is missing")
        var line = waitForVoiceLine(timeout: 30)
        let before = Int(voiceField("sched", in: line)) ?? 0
        quack.tap()
        // The core keeps one one-shot sound and a later idle emotion replaces
        // a queued quack — that is the "one voice" rule, and tapping again is
        // the interaction it allows. Keep asking until one reaches the engine.
        var lastTap = Date()
        let deadline = Date().addingTimeInterval(30)
        while Date() < deadline {
            line = voiceStateElement().exists ? voiceStateElement().label : line
            let now = Int(voiceField("sched", in: line)) ?? 0
            if now > before && voiceField("tag", in: line) == "chirp" { break }
            if Date().timeIntervalSince(lastTap) >= 1 {
                quack.tap()
                lastTap = Date()
            }
            usleep(200_000)
        }
        let after = Int(voiceField("sched", in: line)) ?? 0
        XCTAssertGreaterThan(after, before, "the quack never reached the audio engine: \(line)")
        XCTAssertEqual(
            voiceField("tag", in: line), "chirp",
            "the scheduled sound was not the quack: \(line)"
        )
        XCTAssertEqual(
            voiceField("engine", in: line), "1",
            "the engine stopped while quacking: \(line)"
        )
        XCTAssertEqual(
            voiceField("player", in: line), "1",
            "the player node is not playing after the quack: \(line)"
        )
    }

    /// The two games live inline on the Play-more page (no route of their
    /// own), so a dead button there would pass every static gate: starting
    /// the echo game must reach round 1 once the duck has sung its sequence,
    /// and a rock throw must draw the duck's own answer. The score is only
    /// asserted as a readable tally — a draw leaves it at zero legitimately.
    func testThePlayPagesGamesAnswer() throws {
        let more = app.buttons["duck-more"]
        XCTAssertTrue(more.waitForExistence(timeout: 15), "the More button is missing")
        more.tap()
        let playMore = app.buttons["more-playmore"]
        XCTAssertTrue(playMore.waitForExistence(timeout: 10), "the Play-more row is missing")
        playMore.tap()

        // The games sit at the foot of the page; scroll the sheet until the
        // Start button is reachable. Swiping up inside a sheet scrolls it.
        let start = anyElement("echo-start")
        var swipes = 0
        while !(start.exists && start.isHittable) && swipes < 12 {
            app.swipeUp()
            swipes += 1
        }
        XCTAssertTrue(start.exists && start.isHittable, "the echo game is not on the Play-more page")
        start.tap()

        let echoStatus = anyElement("echo-status")
        var echoLabel = ""
        let echoDeadline = Date().addingTimeInterval(20)
        repeat {
            echoLabel = echoStatus.exists ? echoStatus.label : ""
            if echoLabel == "Round 1" { break }
            usleep(200_000)
        } while Date() < echoDeadline
        XCTAssertEqual(echoLabel, "Round 1", "the echo game never began a round after Start")

        let rock = anyElement("rps-rock")
        var moreSwipes = 0
        while !(rock.exists && rock.isHittable) && moreSwipes < 12 {
            app.swipeUp()
            moreSwipes += 1
        }
        XCTAssertTrue(rock.exists && rock.isHittable, "no rock hand on the Play-more page")
        rock.tap()

        let answer = anyElement("rps-duck")
        XCTAssertTrue(answer.waitForExistence(timeout: 10), "the duck never answered the throw")
        XCTAssertTrue(
            answer.label.hasPrefix("The duck threw"),
            "the duck's answer names no hand: \(answer.label)"
        )
        let status = anyElement("rps-status")
        XCTAssertNotEqual(status.label, "Start", "the round produced no outcome")
        let score = anyElement("rps-score").label
        XCTAssertTrue(
            score.hasPrefix("You ") && score.contains(" · Duck "),
            "the tally row is unreadable: \(score)"
        )
    }

    /// D1: the first screen at the largest accessibility text size. The deck
    /// labels grow (two lines allowed), their containers grow with them, and
    /// nothing leaves the screen or overlaps a neighbour.
    func testFirstScreenSurvivesAccessibilityXXXL() throws {
        app.terminate()
        app = XCUIApplication()
        app.launchArguments += [
            "-duck.language", "EN",
            "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL",
        ]
        app.launch()
        let ids = ["duck-feed", "duck-skills", "duck-quack", "duck-grab", "duck-more"]
        var frames: [CGRect] = []
        for id in ids {
            let button = app.buttons[id]
            XCTAssertTrue(button.waitForExistence(timeout: 30), "\(id) is missing at Accessibility XXXL")
            XCTAssertTrue(button.isHittable, "\(id) is not tappable at Accessibility XXXL")
            frames.append(button.frame)
        }
        let screen = app.frame.insetBy(dx: -1, dy: -1)
        for (index, frame) in frames.enumerated() {
            XCTAssertTrue(screen.contains(frame), "\(ids[index]) leaves the screen: \(frame) in \(app.frame)")
        }
        for i in frames.indices {
            for j in frames.indices where j > i {
                XCTAssertFalse(frames[i].intersects(frames[j]), "\(ids[i]) overlaps \(ids[j])")
            }
        }
        XCTAssertTrue(
            app.buttons["duck-time"].waitForExistence(timeout: 10),
            "the time rail vanished at Accessibility XXXL"
        )
        openMore()
        XCTAssertTrue(
            app.staticTexts["more-title"].exists,
            "the drawer title vanished at Accessibility XXXL"
        )
        XCTAssertTrue(
            app.buttons["more-close"].isHittable,
            "the drawer close is unreachable at Accessibility XXXL"
        )
    }

    /// D4 sweep: every dense sheet at Accessibility XXXL. Each one opens
    /// with its title as the first focus stop, its close and key controls
    /// stay tappable at 44 pt, and closing the drawer returns focus to the
    /// button that opened it (the probe value is the real
    /// @AccessibilityFocusState the modifier drives).
    func testDenseSheetsSurviveAccessibilityXXXL() throws {
        app.terminate()
        app = XCUIApplication()
        app.launchArguments += [
            "-duck.language", "EN",
            "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL",
            "-duck.focusProbe", "YES",
        ]
        app.launch()
        let more = app.buttons["duck-more"]
        XCTAssertTrue(more.waitForExistence(timeout: 30), "the More button is missing at Accessibility XXXL")
        let moreProbes = focusProbeCount()
        more.tap()

        let moreControls = [
            "more-close", "more-path", "more-blocks", "more-dance", "more-playmore",
            "more-peers", "more-chorus", "more-gifts", "more-p2", "more-quests",
            "more-diary", "more-postcards", "more-dex", "more-ai", "more-night",
            "more-duckpanel", "more-tools",
        ]
        assertSheetFocus("more-title", sheet: "More", probesBefore: moreProbes)
        assertHitTargets(sheet: "More", ids: moreControls)

        // Top to bottom, the drawer's own order: scrolling stays one-way.
        openDense("more-blocks", title: "rules-title", close: "rules-close", sheet: "Blocks",
                  controls: ["rules-close", "rules-share", "rules-paste"])
        openDense("more-dance", title: "dance-title", close: "dance-close", sheet: "Dance",
                  controls: ["dance-close", "dance-record", "dance-play", "dance-clear",
                             "dance-try-roulade"])
        openDense("more-playmore", title: "play-more-title", close: "sheet-close-shared", sheet: "Play more",
                  controls: ["sheet-close-shared", "play-more-mode-drive",
                             "play-more-ab-load", "play-more-push", "play-more-hud"])
        openDense("more-peers", title: "peers-title", close: "peers-close", sheet: "Neighbours",
                  controls: ["peers-close", "ensemble-formation", "ensemble-roles",
                             "ensemble-choir", "chorus-start", "peers-empty-action"])
        openDense("more-quests", title: "progress-title", close: "progress-close", sheet: "Progress",
                  controls: ["progress-close"])
        openDense("more-diary", title: "diary-title", close: "diary-close", sheet: "Diary",
                  controls: ["diary-close", "diary-empty-state-action"])
        openDense("more-postcards", title: "postcards-title", close: "postcards-close", sheet: "Postcards",
                  controls: ["postcards-close", "postcards-empty-state-action"])
        openDense("more-dex", title: "collection-title", close: "collection-close", sheet: "Collection",
                  controls: ["collection-close", "collection-refresh"])
        openDense("more-ai", title: "ai-title", close: "ai-close", sheet: "AI",
                  controls: ["ai-close", "ai-save", "ai-think", "chat-send"])
        openDense("more-duckpanel", title: "duck-panel-title", close: "sheet-close-shared", sheet: "Duck panel",
                  controls: ["sheet-close-shared", "duck-panel-heart", "duck-panel-flashlight",
                             "duck-panel-language", "duck-panel-compass", "alias-open"])
        openDense("more-tools", title: "tools-title", close: "sheet-close-shared", sheet: "Tools",
                  controls: ["sheet-close-shared", "tools-parent", "tools-lamp",
                             "tools-backup-export", "tools-backup-import", "tools-tof",
                             "duck-panel-big", "days-open"])

        // Nested dense pages: words under the duck panel, days and big
        // buttons under tools.
        XCTAssertTrue(tapWhenVisible(app.buttons["more-duckpanel"]), "Duck panel: row unreachable")
        XCTAssertTrue(anyElement("duck-panel-title").waitForExistence(timeout: 10))
        let aliasProbes = focusProbeCount()
        XCTAssertTrue(tapWhenVisible(app.buttons["alias-open"]), "Words: alias row unreachable")
        assertSheetFocus("alias-title", sheet: "Words", probesBefore: aliasProbes)
        assertHitTargets(sheet: "Words", ids: ["alias-close", "alias-add"])
        app.buttons["alias-close"].tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement("alias-title")
        )], timeout: 6)
        app.buttons["sheet-close-shared"].tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement("duck-panel-title")
        )], timeout: 6)

        XCTAssertTrue(tapWhenVisible(app.buttons["more-tools"]), "Tools: row unreachable")
        XCTAssertTrue(anyElement("tools-title").waitForExistence(timeout: 10))
        let daysProbes = focusProbeCount()
        XCTAssertTrue(tapWhenVisible(app.buttons["days-open"]), "Days: days row unreachable")
        assertSheetFocus("days-title", sheet: "Days", probesBefore: daysProbes)
        assertHitTargets(sheet: "Days", ids: ["days-close", "days-empty-state-action"])
        app.buttons["days-close"].tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement("days-title")
        )], timeout: 6)
        let bigProbes = focusProbeCount()
        XCTAssertTrue(tapWhenVisible(app.buttons["duck-panel-big"]), "Big buttons: row unreachable")
        assertSheetFocus("big-title", sheet: "Big buttons", probesBefore: bigProbes)
        assertHitTargets(sheet: "Big buttons",
                         ids: ["big-close", "big-action-0", "big-action-1", "big-action-2", "big-action-3"])
        app.buttons["big-close"].tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement("big-title")
        )], timeout: 6)
        app.buttons["sheet-close-shared"].tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement("tools-title")
        )], timeout: 6)

        // The drawer closes and focus returns to the More button.
        closeMore()
        assertStageFocus("duck-more", sheet: "More return")

        // The instrument is the densest surface: same focus and hit rules.
        let instrumentProbes = focusProbeCount()
        app.buttons["duck-time"].tap()
        assertSheetFocus("sheet-title", sheet: "Instrument", probesBefore: instrumentProbes)
        assertHitTargets(sheet: "Instrument", ids: [
            "sheet-close", "time-pause.fill", "export-vetbook", "vetbook-card-open",
            "collection-open", "postcards-open", "diary-open", "ai-open",
        ])
        app.buttons["sheet-close"].tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement("sheet-title")
        )], timeout: 6)
        assertStageFocus("duck-time", sheet: "Instrument return")
    }

    /// XCUITest cannot inspect VoiceOver focus directly; each sheet title
    /// carries a test-only probe the first-focus modifier arms on appear, so
    /// a new probe past the pre-open count proves this sheet's first stop
    /// ran and set @AccessibilityFocusState.
    private func focusProbeCount() -> Int {
        app.descendants(matching: .any).matching(identifier: "sheet-focus-probe").count
    }

    private func assertSheetFocus(_ id: String, sheet: String, probesBefore: Int) {
        let element = anyElement(id)
        XCTAssertTrue(element.waitForExistence(timeout: 10), "\(sheet): the first element \(id) is missing")
        let deadline = Date().addingTimeInterval(6)
        while Date() < deadline {
            if focusProbeCount() > probesBefore { return }
            usleep(100_000)
        }
        XCTFail("\(sheet): the first-focus anchor never armed for \(id)")
    }

    /// Closing returns focus to the stage control that opened the sheet; its
    /// test-only badge is armed only while no sheet is up.
    private func assertStageFocus(_ id: String, sheet: String) {
        let element = app.buttons[id]
        XCTAssertTrue(element.waitForExistence(timeout: 10), "\(sheet): \(id) is missing after close")
        let deadline = Date().addingTimeInterval(6)
        while Date() < deadline {
            if (element.value as? String) == "focused" { return }
            usleep(100_000)
        }
        XCTFail("\(sheet): \(id) did not regain focus (value=\(String(describing: element.value)))")
    }

    /// Tap an element that may have scrolled below the fold at AX3. Swipes
    /// the topmost scroll view until the element is actually hittable; a
    /// plain tap on an off-screen row fails without a useful message.
    private func tapWhenVisible(_ element: XCUIElement, swipes: Int = 8) -> Bool {
        var count = 0
        while !(element.exists && element.isHittable) && count < swipes {
            app.swipeUp()
            count += 1
        }
        count = 0
        while !(element.exists && element.isHittable) && count < swipes {
            app.swipeDown()
            count += 1
        }
        guard element.exists && element.isHittable else { return false }
        element.tap()
        return true
    }

    /// Open a drawer row's sheet, assert its first-focus element and the
    /// 44 pt floor of the named controls, then close it back to the drawer.
    private func openDense(
        _ row: String,
        title: String,
        close: String,
        sheet: String,
        controls: [String]
    ) {
        let button = app.buttons[row]
        XCTAssertTrue(button.waitForExistence(timeout: 10), "\(sheet): the drawer row \(row) is missing")
        let probesBefore = focusProbeCount()
        XCTAssertTrue(tapWhenVisible(button), "\(sheet): the drawer row \(row) never became reachable")
        assertSheetFocus(title, sheet: sheet, probesBefore: probesBefore)
        assertHitTargets(sheet: sheet, ids: controls)
        let closeButton = app.buttons[close]
        XCTAssertTrue(closeButton.waitForExistence(timeout: 5), "\(sheet): close \(close) is missing")
        XCTAssertTrue(closeButton.isHittable, "\(sheet): close \(close) is unreachable")
        closeButton.tap()
        _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(
            predicate: NSPredicate(format: "exists == false"),
            object: anyElement(title)
        )], timeout: 6)
        XCTAssertTrue(
            app.staticTexts["more-title"].waitForExistence(timeout: 6),
            "\(sheet): closing did not return to the drawer"
        )
    }

    /// The 44 pt audit for the controls the sheet really shows: each named
    /// element, when hittable, must have a full-size target.
    private func assertHitTargets(sheet: String, ids: [String]) {
        for id in ids {
            let element = anyElement(id)
            guard element.exists && element.isHittable else { continue }
            let frame = element.frame
            XCTAssertGreaterThanOrEqual(
                frame.height, 43,
                "\(sheet): \(id) is \(frame.height) pt tall at Accessibility XXXL"
            )
            XCTAssertGreaterThanOrEqual(
                frame.width, 43,
                "\(sheet): \(id) is \(frame.width) pt wide at Accessibility XXXL"
            )
        }
    }

    // MARK: - Component states (QA leftover 1)

    /// The accessibility trait is re-read on the next frame; a single read
    /// right after a tap is a race. Poll briefly, like the label waits.
    private func waitForSelected(_ element: XCUIElement, _ expected: Bool, timeout: TimeInterval = 5) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            if element.isSelected == expected { return true }
            usleep(100_000)
        }
        return element.isSelected == expected
    }

    /// The component contract's state matrix, asserted by real interaction:
    /// a segmented control's selected trait follows the tap, and a toggle
    /// row's selected trait flips. The matrix was a static contract; this
    /// pins the two behaviours it names — selected and default — to the
    /// running app instead of the source text.
    func testComponentStatesMoveWithRealTaps() throws {
        app.terminate()
        app = XCUIApplication()
        app.launchArguments += ["-duck.language", "EN"]
        app.launch()
        XCTAssertTrue(
            app.buttons["duck-more"].waitForExistence(timeout: 60),
            "the More button is missing"
        )
        app.buttons["duck-more"].tap()
        let playMore = app.buttons["more-playmore"]
        XCTAssertTrue(playMore.waitForExistence(timeout: 10), "the Play-more row is missing")
        playMore.tap()
        XCTAssertTrue(
            app.staticTexts["play-more-title"].waitForExistence(timeout: 10),
            "the Play-more page did not open"
        )

        // DuckSegmented: exactly one option is selected, and a tap moves the
        // trait to the new option (labels are Copy.stick's English words).
        // The drawer stays composed behind this sheet and its 玩一玩 row
        // note is also the current stick word, so the label matches twice:
        // operate on the HITTABLE one (the sheet in front).
        func hittable(_ label: String) -> XCUIElement? {
            let query = app.staticTexts.matching(NSPredicate(format: "label == %@", label))
            for index in 0..<query.count {
                let element = query.element(boundBy: index)
                if element.isHittable { return element }
            }
            return nil
        }
        let drive = hittable("drive")
        let look = hittable("look")
        XCTAssertNotNil(drive, "no hittable drive segment")
        XCTAssertNotNil(look, "no hittable look segment")
        guard let drive, let look else { return }
        XCTAssertTrue(drive.isSelected, "the current stick mode is not selected")
        XCTAssertFalse(look.isSelected, "two segments claim selection")
        look.tap()
        XCTAssertTrue(waitForSelected(look, true), "tapping the look segment did not select it")
        XCTAssertTrue(waitForSelected(drive, false), "the old segment kept selection")
        drive.tap()
        XCTAssertTrue(waitForSelected(drive, true), "restoring the drive segment failed")

        // DuckListRow as a toggle (DuckToggle's on/off value): the row's
        // selected trait flips with the tap and flips back.
        app.buttons["sheet-close-shared"].tap()
        let p2 = app.buttons["more-p2"]
        XCTAssertTrue(p2.waitForExistence(timeout: 10), "the two-player row is missing")
        let before = p2.isSelected
        p2.tap()
        XCTAssertTrue(
            waitForSelected(p2, !before),
            "the toggle row's selected trait did not flip"
        )
        p2.tap()
        XCTAssertTrue(
            waitForSelected(p2, before),
            "the toggle row did not flip back"
        )
    }

}
