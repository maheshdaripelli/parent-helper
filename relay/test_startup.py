import json
import os
import threading
import unittest
from unittest.mock import patch

import firebase_admin
from firebase_admin import credentials, messaging
from family import FIREBASE_TIMEOUT, firebase_components


class StartupTests(unittest.TestCase):
    def start(self, send):
        env = {"PARENTHELPER_FIREBASE_SERVICE_ACCOUNT": json.dumps({}),
               "PARENTHELPER_FIREBASE_DATABASE_URL": "https://example.firebaseio.com"}
        with patch.dict(os.environ, env), patch.object(credentials, "Certificate"), \
                patch.object(firebase_admin, "initialize_app") as init, \
                patch("firebase_admin.db.reference"), patch.object(messaging, "send", send):
            result = []
            starter = threading.Thread(target=lambda: result.append(firebase_components()), daemon=True)
            starter.start()
            starter.join(5)
            self.assertFalse(starter.is_alive(), "startup waited for the Firebase check")
            self.assertEqual(len(result), 1)
            for t in threading.enumerate():
                if t.name == "fcm-validation" and not getattr(self, "release", None):
                    t.join(5)
            return init, result[0]

    def test_stuck_firebase_check_does_not_delay_startup(self):
        self.release = threading.Event()
        self.addCleanup(self.release.set)
        entered = threading.Event()
        def stuck(*args, **kwargs):
            entered.set()
            self.release.wait(30)
        init, _ = self.start(stuck)
        self.assertTrue(entered.wait(5))
        self.assertEqual(init.call_args.args[1]["httpTimeout"], FIREBASE_TIMEOUT)

    def test_failed_check_is_not_fatal(self):
        def broken(*args, **kwargs):
            raise OSError("unreachable")
        _, components = self.start(broken)
        self.assertEqual(len(components), 2)


if __name__ == "__main__":
    unittest.main()
