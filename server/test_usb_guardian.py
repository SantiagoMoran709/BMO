import subprocess
import unittest
from usb_guardian import repair,linked,valid_serial

class GuardianTests(unittest.TestCase):
    def test_disconnect_reconnect_and_do_not_restart_app(self):
        online=False; mapping=False; calls=[]
        def run(serial,*args):
            nonlocal mapping
            self.assertEqual(serial,'PHONE1234'); calls.append(args)
            if not online: raise OSError('offline')
            if args==('get-state',): return 'device\n'
            if args==('reverse','--list'): return 'UsbFfs tcp:8765 tcp:8765\n' if mapping else ''
            if args==('reverse','tcp:8765','tcp:8765'): mapping=True;return ''
            self.fail('Operación inesperada: '+repr(args))
        self.assertEqual(repair('PHONE1234',run),'esperando teléfono autorizado')
        online=True
        self.assertEqual(repair('PHONE1234',run),'enlace restaurado')
        self.assertEqual(repair('PHONE1234',run),'conectado')
        self.assertEqual(calls.count(('reverse','tcp:8765','tcp:8765')),1)
        online=False;mapping=False
        repair('PHONE1234',run);online=True
        self.assertEqual(repair('PHONE1234',run),'enlace restaurado')
        self.assertEqual(calls.count(('reverse','tcp:8765','tcp:8765')),2)
    def test_other_port_is_not_our_connection(self):
        self.assertFalse(linked('UsbFfs tcp:8766 tcp:8766'))
        self.assertFalse(linked('UsbFfs tcp:8765 tcp:9999'))
        self.assertTrue(linked('UsbFfs tcp:8765 tcp:8765'))
    def test_unauthorized_device_is_not_modified(self):
        calls=[]
        def run(serial,*args): calls.append(args);return 'unauthorized'
        self.assertEqual(repair('PHONE1234',run),'esperando teléfono autorizado')
        self.assertEqual(calls,[('get-state',)])
    def test_invalid_device_or_wifi_serial(self):
        for value in ('127.0.0.1:5555','../test','',None):
            with self.assertRaises(ValueError):valid_serial(value)
    def test_timeout_does_not_stop_retries(self):
        def run(serial,*args): raise subprocess.TimeoutExpired('adb',5)
        self.assertEqual(repair('PHONE1234',run),'esperando teléfono autorizado')

if __name__=='__main__':unittest.main()
