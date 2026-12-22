import unittest
from server.usb_recovery import Recovery
from unittest.mock import patch,Mock
from server.usb_guardian import ensure_daemon

class RecoveryTests(unittest.TestCase):
    def test_daemon_is_started_before_short_device_query(self):
        run=Mock()
        with patch('server.usb_guardian.socket.create_connection',side_effect=OSError):ensure_daemon(run)
        run.assert_called_once_with('start-server')
        run.reset_mock()
        with patch('server.usb_guardian.socket.create_connection'):ensure_daemon(run)
        run.assert_not_called()
    def test_only_our_offline_transport_can_be_restarted(self):
        recovery=Recovery();calls=[]
        def run(*args):calls.append(args);return 'List of devices attached\nPHONE1234 offline\n'
        for now in (0,16):recovery.step('PHONE1234','esperando teléfono autorizado',run,lambda _:True,now)
        self.assertIn(('start-server',),calls)
    def test_physically_connected_but_invisible_daemon_restarts_after_grace(self):
        recovery=Recovery();calls=[]
        def run(*args):calls.append(args);return 'List of devices attached\n\n'
        missing='esperando teléfono autorizado'
        recovery.step('PHONE1234',missing,run,lambda _:True,now=0)
        recovery.step('PHONE1234',missing,run,lambda _:True,now=14)
        self.assertEqual(calls,[])
        state=recovery.step('PHONE1234',missing,run,lambda _:True,now=16)
        self.assertIn('recuperado',state);self.assertEqual(calls,[('devices',),('kill-server',),('start-server',)])
        self.assertEqual(recovery.restarts,1)
        recovery.step('PHONE1234',missing,run,lambda _:True,now=100)
        self.assertEqual(recovery.restarts,1)
        recovery.step('PHONE1234','conectado',run,lambda _:True,now=110)
        self.assertIsNone(recovery.missing_since)
    def test_no_hardware_no_restart_and_other_device_or_auth_not_interrupted(self):
        for physical,listing in [(False,'List of devices attached\n'),(True,'List of devices attached\nOTHER123 device\n'),(True,'List of devices attached\nPHONE1234 unauthorized\n')]:
            recovery=Recovery();calls=[]
            def run(*args):calls.append(args);return listing
            for now in (0,16,40):recovery.step('PHONE1234','esperando teléfono autorizado',run,lambda _:physical,now)
            self.assertNotIn(('kill-server',),calls)

if __name__=='__main__':unittest.main()
