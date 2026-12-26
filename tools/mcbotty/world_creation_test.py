"""A world-creation click can time out after it has reached Minecraft."""
from unittest import TestCase
from unittest.mock import Mock, call, patch
from urllib.error import URLError

import ui


def status(screen):
    return {"screen": {"class": screen, "present": bool(screen)}, "in_world": not screen}


class WorldCreationTest(TestCase):
    def driver(self, screens):
        session = ui.Session.__new__(ui.Session)
        session.name = "controls"
        session.status = Mock(side_effect=[status(name) for name in screens])
        session.click = Mock()
        session.act = Mock()
        session.click_tab = Mock()
        session.cycle_until = Mock()
        return session

    @patch("ui.time.sleep")
    def test_wait_for_confirmation_after_ambiguous_click(self, _):
        session = self.driver(["TitleScreen", "GenericMessageScreen", "CreateWorldScreen",
                               "ProgressScreen", "ConfirmScreen", "Loading", ""])
        session.click.side_effect = [SystemExit("world: mouse ('click',) failed"), None, None, None]
        session.create_world("402")
        self.assertEqual(session.click.call_args_list, [
            call("world", "Singleplayer"), call("world", "Seed for the world generator"),
            call("world", "Create New World"), call("world", "Yes")])
        session.act.assert_called_once_with("world", "text", "402")

    def test_existing_list_creates_fresh_world_without_confirmation(self):
        session = self.driver(["TitleScreen", "SelectWorldScreen", "CreateWorldScreen", ""])
        session.create_world("401263")
        self.assertEqual(session.click.call_args_list, [
            call("world", "Singleplayer"), call("world", "Create New World"),
            call("world", "Seed for the world generator"), call("world", "Create New World")])

    @patch("ui.time.sleep")
    def test_transport_timeout_retries_only_status(self, _):
        session = self.driver([])
        session.status.side_effect = [status("TitleScreen"), status("CreateWorldScreen"),
                                      URLError(TimeoutError()), status("ConfirmScreen"), status("")]
        session.click.side_effect = [None, None, TimeoutError(), None]
        session.create_world("402")
        self.assertEqual(session.click.call_args_list, [
            call("world", "Singleplayer"), call("world", "Seed for the world generator"),
            call("world", "Create New World"), call("world", "Yes")])

    @patch("ui.time.sleep")
    @patch("ui.time.monotonic", side_effect=[0, 0, 0, 1, 301])
    def test_transport_retry_has_a_deadline(self, *_):
        session = self.driver([])
        session.status.side_effect = [status("TitleScreen"), ConnectionResetError()]
        session.click.side_effect = URLError(TimeoutError())
        with self.assertRaisesRegex(SystemExit, "timed out after 300s"):
            session.create_world("402")
        session.click.assert_called_once_with("world", "Singleplayer")

    def test_missing_widget_still_fails(self):
        session = self.driver(["TitleScreen"])
        session.click.side_effect = SystemExit("no widget")
        with self.assertRaisesRegex(SystemExit, "no widget"):
            session.create_world("402")
