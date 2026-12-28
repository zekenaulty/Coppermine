"""Home-move controls run without launching clients or issuing game commands."""
from pathlib import Path
import sys
import unittest
from unittest.mock import Mock, call, patch

sys.path.insert(0, str(Path(__file__).resolve().parent / "scenarios"))
import home_move


class HomeMoveTest(unittest.TestCase):
    def setUp(self):
        self.pair = Mock()
        self.pair.evidence = Path("qa-evidence")
        self.pair.alpha.name, self.pair.bravo.name = "MoveAlpha", "MoveBravo"
        self.pair.server.dir = Path("qa-server-home")
        self.pair.players = {"alpha": self.pair.alpha}
        self.origin = (17393, 67, -323)
        self.move = home_move.Move(self.pair, {"owner": "-1,0,0,1", "origin": self.origin, "shift": [16, 1, -32]})

    def test_claims_cover_every_intersected_column_exactly_once(self):
        self.move.claim_at = lambda p: (p[0] // 16, p[2] // 16)
        for x in range(-16, 0):
            for z in range(16):
                claims = list(self.move.claims((x, 64, z)).values())
                expected = {(a // 16, b // 16) for a in range(x - 24, x + 24) for b in range(z - 24, z + 24)}
                self.assertCountEqual(claims, expected)
        self.assertEqual(len(self.move.claims(self.origin)), 16)

    def test_live_claim_replies(self):
        self.pair.server.run.side_effect = ["Chunk not claimed\n", "Wilderness", "Owner: McBotty_Pair\nForce Loaded: false", "unknown"]
        self.assertEqual([self.move.claim_at(self.origin) for _ in range(4)],
                         ["wilderness", "wilderness", "Owner: McBotty_Pair Force Loaded: false", "unknown"])

    @patch("home_move.world_files.read")
    def test_registry_requires_an_ordinary_save_receipt(self, read):
        self.pair.server.run.return_value = "Saving the game"
        with self.assertRaisesRegex(RuntimeError, "save failed"):
            self.move.home()
        self.pair.server.run.assert_called_once_with("registry", "save-all")
        read.assert_not_called()

    def tickets(self, *, fail_at=None, loaded=True, stuck=None):
        active = set()

        def command(step, cmd):
            if cmd.startswith("execute if loaded"):
                return "Test passed" if loaded else "Test failed"
            _, action, pos = cmd.split(" ", 2)
            if action == "query":
                return "is marked for force loading" if pos in active else "is not marked for force loading"
            if action == "add":
                if len(active) == fail_at:
                    return "No chunks were marked for force loading"
                active.add(pos)
                return "Marked chunk [...]"
            self.assertEqual(action, "remove")
            self.assertIn(pos, active)
            if pos != stuck:
                active.remove(pos)
            return "Unmarked chunk [...]"
        self.move.wilds = Mock(side_effect=command)
        return active

    @patch("home_move.world_files.area")
    @patch("home_move.read_live", side_effect=RuntimeError("deferred"))
    def test_deferred_read_skips_chunks_and_releases_the_vacated_site(self, guard, area):
        active = self.tickets()
        with self.assertRaisesRegex(RuntimeError, "deferred"):
            with self.move.hold(self.origin):
                self.move.area(home_move.add(self.origin, home_move.LOW))
        guard.assert_called_once()
        self.assertEqual(list(guard.call_args.args[2]), [self.pair.alpha])
        area.assert_not_called()
        commands = [c.args[1] for c in self.move.wilds.call_args_list]
        self.assertEqual(sum("query" in c for c in commands), 32)
        self.assertFalse(active)
        self.assertEqual(sum(cmd.startswith("execute if loaded") for cmd in commands), 16)

    def test_only_acknowledged_tickets_released_on_partial_failure(self):
        active = self.tickets(fail_at=2)
        with self.assertRaisesRegex(RuntimeError, "cannot confirm ticket"):
            with self.move.hold(self.origin):
                self.fail("inspected an unheld site")
        self.assertFalse(active)
        self.assertEqual(sum("remove" in c.args[1] for c in self.move.wilds.call_args_list), 2)

    @patch("home_move.time.monotonic", side_effect=[0, 61])
    def test_load_timeout_releases_all_held_chunks(self, clock):
        active = self.tickets(loaded=False)
        with self.assertRaises(TimeoutError):
            with self.move.hold(self.origin):
                self.fail("inspected an unloaded site")
        self.assertFalse(active)

    def test_failed_release_still_cleans_other_chunks(self):
        active = self.tickets(stuck="17408 -304")
        with self.assertRaisesRegex(RuntimeError, "cannot verify release"):
            with self.move.hold(self.origin):
                self.assertEqual(len(active), 16)
        self.assertEqual(active, {"17408 -304"})

    def test_foreign_or_unknown_tickets_are_untouched(self):
        self.move.wilds = Mock(return_value="already marked")
        with self.assertRaisesRegex(RuntimeError, "force-loaded"):
            with self.move.hold(self.origin):
                self.fail("inspected an occupied site")
        self.assertTrue(all("query" in c.args[1] for c in self.move.wilds.call_args_list))

    def test_missing_move_result_preserves_evidence_without_resubmitting(self):
        self.move.stand = Mock()
        self.move.request = Mock(return_value={"seconds": 600, "chat": []})
        with self.assertRaisesRegex(SystemExit, "move not confirmed"):
            self.move.move()
        self.move.request.assert_called_once()
        self.assertEqual(self.move.report["moves"], [self.move.request.return_value])

    @patch("home_move.shutil.copyfile")
    def test_move_records_both_arrivals_and_selects_the_party_snapshot(self, copy):
        self.move.stand = Mock()
        self.pair.players["bravo"] = self.pair.bravo
        self.pair.server.pos.side_effect = [(0, 65, 0), (2, 65, 0), (16, 66, -32), (18, 66, -32)]
        self.move.home = Mock(return_value={"-1,0,0,1": (self.origin, home_move.add(self.origin, self.move.shift))})
        self.move.request = Mock(return_value={"chat": ["Coppermine  Your base moved to ..."]})
        self.move.move()
        self.move.stand.assert_called_once_with(self.origin)
        self.assertEqual(self.move.report["before_move"]["MoveAlpha"]["pos"], (0, 65, 0))
        self.assertEqual(self.move.report["after_move"]["MoveAlpha"]["pos"], (16, 66, -32))
        self.assertEqual(self.move.report["after_move"]["MoveBravo"]["pos"], (18, 66, -32))
        copy.assert_called_once_with(self.move.world / "data/coppermine_home_moves/ffffffff-0000-0000-0000-000000000001.dat",
                                     self.move.record)

    @patch("home_move.time.sleep")
    def test_confirm_only_matching_prompt_once(self, sleep):
        prompt = "[Move base]  Nothing changes until you click this or run /coppermine rtp home move confirm within a minute."
        self.pair.alpha.chat_since.side_effect = [[prompt.replace("move confirm", "revert confirm")], [prompt], [prompt],
                                                 ["Coppermine  Your base moved to ..."], ["Coppermine  Your base moved to ..."]]
        self.move.request("move", home_move.MOVE_ENDS)
        self.assertEqual(sleep.call_count, 3)
        self.assertEqual(self.pair.alpha.act.call_args_list, [call("move", "command", home_move.MOVE),
                                                             call("move", "command", home_move.MOVE + " confirm")])

    @patch("home_move.time.sleep")
    def test_ignore_player_lookalikes_and_preserve_the_terminal_line(self, sleep):
        prompt = "[Undo move]  Nothing changes until you click this or run /coppermine rtp home revert confirm within a minute."
        denied = "Coppermine  Your base was not moved back: the destination includes claimed land at 2, 4."
        self.pair.alpha.chat_since.side_effect = [
            ["<MoveBravo> " + prompt, "<MoveBravo> " + denied],
            [prompt],
            [prompt, denied, "Coppermine  A", "Coppermine  B"],
        ]
        self.move.undo("denied", "was not moved back: the destination includes claimed land")
        self.assertEqual(sleep.call_count, 2)
        self.assertEqual(self.move.report["denied"]["chat"][1], denied)
        self.assertEqual(self.pair.alpha.act.call_count, 2)

    def test_search_error_ends_wait_without_a_second_command(self):
        self.pair.alpha.chat_since.return_value = ["Coppermine  Wilds search failed. Ask an operator to check the server log."]
        self.move.request("move", home_move.MOVE_ENDS)
        self.pair.alpha.act.assert_called_once_with("move", "command", home_move.MOVE)

    @patch("home_move.time.sleep", side_effect=AssertionError("should stop at the prompt"))
    def test_unexpected_prompt_aborts_refusal_and_cleans_force_load(self, sleep):
        self.move.stand = Mock()
        self.move.claim_at = Mock(return_value=f"Owner: McBotty_Pair / {self.move.owner.hex} Force Loaded: false")
        self.pair.server.run.side_effect = ["Forceloaded chunks: 1\n", "Released"]
        self.pair.alpha.chat_since.return_value = [
            "[Move base]  Nothing changes until you click this or run /coppermine rtp home move confirm within a minute."
        ]
        with self.assertRaisesRegex(RuntimeError, "expected a refusal"):
            self.move.refuse()
        sleep.assert_not_called()
        self.pair.alpha.act.assert_called_once_with("refuse", "command", home_move.MOVE)
        self.assertTrue(self.pair.server.run.call_args.args[1].endswith(" unload"))

    def test_existing_party_load_is_untouched(self):
        self.move.stand = Mock()
        self.move.claim_at = Mock(return_value=f"Owner: McBotty_Pair / {self.move.owner.hex} Force Loaded: true")
        with self.assertRaisesRegex(RuntimeError, "unforced party claim"):
            self.move.refuse()
        self.pair.server.run.assert_not_called()

    def test_failed_claim_does_not_issue_undo_or_unclaim(self):
        self.move.stand = Mock()
        self.move.claim_at = Mock(return_value="wilderness")
        self.pair.server.run.return_value = "Claimed chunks: 0"
        self.move.request = Mock()
        with self.assertRaisesRegex(RuntimeError, "failed to claim"):
            self.move.blocked()
        self.move.request.assert_not_called()
        self.pair.server.run.assert_called_once()

    def test_unconfirmed_undo_leaves_blocker_and_skips_next_request(self):
        self.move.stand = Mock()
        self.move.claim_at = Mock(return_value="wilderness")
        self.pair.server.run.return_value = "Claimed chunks: 1"
        self.move.request = Mock(return_value={"chat": []})
        with self.assertRaisesRegex(RuntimeError, "unexpected undo result"):
            self.move.blocked()
        self.move.request.assert_called_once()
        self.pair.server.run.assert_called_once()
        self.assertEqual(self.move.report["revert_while_claimed"], {"chat": []})

    def link_fixture(self, *, ready=True, reciprocal=True):
        inside, partner, outside = (home_move.add(self.origin, p) for p in (*home_move.LINKS, home_move.OUTSIDE))
        self.peers = {inside: partner, partner: inside}
        self.outside_air = ready
        self.move.undo = Mock()
        self.move.look = Mock()

        def run(step, command):
            if command.startswith("execute if block"):
                return "Test passed" if self.outside_air else "Test failed"
            if command.startswith("setblock"):
                self.outside_air = command.endswith(" minecraft:air")
                if self.outside_air:
                    self.peers.pop(outside, None)
                return "Changed the block at 0, 1, 2"
            at = tuple(map(int, command.split()[3:6]))
            if command.startswith("data merge"):
                if at != outside or reciprocal:
                    self.peers[at] = home_move.unpacked(int(command.split(":")[-1][:-2]))
                return "Modified"
            return f"data: {home_move.packed(self.peers.get(at, (0, 0, 0)))}L"

        self.move.wilds = Mock(side_effect=run)
        return inside, partner, outside

    def test_occupied_outside_block_is_untouched(self):
        self.link_fixture(ready=False)
        with self.assertRaisesRegex(RuntimeError, "expected air"):
            self.move.link_refusal(self.origin)
        self.move.undo.assert_not_called()
        self.assertFalse(any("setblock" in c.args[1] for c in self.move.wilds.call_args_list))

    def test_link_setup_failure_releases_only_the_temporary_conduit(self):
        inside, partner, _ = self.link_fixture(reciprocal=False)
        with self.assertRaisesRegex(RuntimeError, "unexpected link"):
            self.move.link_refusal(self.origin)
        self.move.undo.assert_not_called()
        self.assertTrue(self.outside_air)
        self.assertEqual(self.peers, {inside: partner, partner: inside})

    def test_missing_link_refusal_does_not_unblock_pending_undo(self):
        inside, _, outside = self.link_fixture()
        self.move.undo.side_effect = RuntimeError("pending")
        with self.assertRaisesRegex(RuntimeError, "pending"):
            self.move.link_refusal(self.origin)
        self.assertFalse(self.outside_air)
        self.assertEqual(self.peers[inside], outside)
        self.assertEqual(self.peers[outside], inside)

    def test_link_cleanup_even_if_inspection_fails_after_confirmed_refusal(self):
        inside, partner, _ = self.link_fixture()
        self.move.look.side_effect = RuntimeError("inspection")
        with self.assertRaisesRegex(RuntimeError, "inspection"):
            self.move.link_refusal(self.origin)
        self.assertTrue(self.outside_air)
        self.assertEqual(self.peers, {inside: partner, partner: inside})

    def test_refused_final_revert_never_inspects_the_site(self):
        self.move.stand, self.move.home = Mock(), Mock()
        self.move.request = Mock(return_value={"chat": ["Coppermine  Your base was not moved back: ..."]})
        with self.assertRaisesRegex(RuntimeError, "unexpected undo result"):
            self.move.revert()
        self.move.home.assert_not_called()
        self.pair.server.run.assert_called_once()

    @patch("home_move.time.sleep")
    @patch("home_move.stop_and_verify")
    def test_player_still_online_aborts_before_stop(self, stop, sleep):
        self.pair.server.run.return_value = "There are 1 of a max of 4 players online: MoveBravo"
        with self.assertRaisesRegex(RuntimeError, "still online"):
            self.move.restart()
        stop.assert_not_called()
        self.pair.server.launch.assert_not_called()

    @patch("home_move.stop_and_verify", side_effect=TimeoutError)
    def test_unverified_stop_never_relaunches_or_forces_shutdown(self, stop):
        self.pair.server.run.return_value = "There are 0 of a max of 4 players online:"
        with self.assertRaises(TimeoutError):
            self.move.restart()
        self.pair.alpha.disconnect.assert_called_once()
        stop.assert_called_once_with(self.pair.server.dir, self.pair.server.rcon)
        self.pair.restart.assert_not_called()
        self.pair.server.stop.assert_not_called()
        self.pair.server.launch.assert_not_called()
        self.pair.join.assert_not_called()

    @patch("home_move.stop_and_verify", return_value=True)
    def test_verified_stop_precedes_launch_and_rejoin(self, stop):
        self.pair.players["bravo"] = self.pair.bravo
        self.pair.server.run.return_value = "There are 0 of a max of 4 players online:"
        self.pair.attach_mock(stop, "verified")
        self.move.roster = self.pair.validate
        self.move.restart()
        roster = self.move.roster.call_args.args[0]
        self.assertEqual(list(roster), [self.pair.alpha, self.pair.bravo])
        self.assertEqual(self.pair.mock_calls, [call.alpha.disconnect(), call.bravo.disconnect(),
                                               call.server.run("restart", "list"),
                                               call.verified(self.pair.server.dir, self.pair.server.rcon),
                                               call.server.launch(), call.join(), call.validate(roster)])

    def test_split_mate_rejects_an_unexpected_online_player(self):
        self.pair.server.run.return_value = "There are 2 of a max of 4 players online: MoveAlpha, MoveBravo"
        with self.assertRaisesRegex(RuntimeError, "unexpected player"):
            self.move.join_phase("mate", online=False)
        self.pair.bravo.join_server.assert_called_once_with(self.pair.server.address)
        self.pair.alpha.join_server.assert_not_called()

    def test_online_mate_back_requires_a_fresh_login_and_both_clients(self):
        self.pair.players["bravo"] = self.pair.bravo
        self.move.roster = self.pair.validate
        self.move.join_phase("mate_back", online=True)
        self.assertEqual([row[0] for row in self.pair.mock_calls],
                         ["validate", "bravo.disconnect", "bravo.join_server", "validate"])
        for row in self.move.roster.call_args_list:
            self.assertEqual(list(row.args[0]), [self.pair.alpha, self.pair.bravo])


if __name__ == "__main__":
    unittest.main()
