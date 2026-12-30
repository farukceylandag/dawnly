# Test on a phone
USB debugging on, phone unlocked.

1. `python scripts/device.py install` (HyperOS asks on the phone; the user accepts).
2. `python scripts/device.py open` and `python scripts/device.py today`.
3. `python scripts/device.py notify` posts a test notification; open Today again.
4. `python scripts/device.py shot shot.png` and look at it. `python scripts/device.py logs` for crashes.
5. `python scripts/device.py stop` when done.

Only the user grants notification access and Autostart. Without Autostart, HyperOS never binds the listener.
Screenshots can hold private notifications: keep them out of the repository.
