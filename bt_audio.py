"""Windows classic Bluetooth audio links. No inquiry or unpairing."""
import ctypes as c
from ctypes import wintypes as w
from contextlib import contextmanager
import re
import time


class Search(c.Structure):
    _fields_ = [('size',w.DWORD),('authenticated',w.BOOL),('remembered',w.BOOL),
                ('unknown',w.BOOL),('connected',w.BOOL),('inquiry',w.BOOL),
                ('timeout',c.c_ubyte),('radio',w.HANDLE)]


class Device(c.Structure):
    _fields_ = [('size',w.DWORD),('address',c.c_uint64),('cod',w.DWORD),
                ('connected',w.BOOL),('remembered',w.BOOL),('authenticated',w.BOOL),
                ('seen',w.WORD*8),('used',w.WORD*8),('name',c.c_wchar*248)]


def _api():
    bt = c.WinDLL('bthprops.cpl',use_last_error=True)
    bt.BluetoothFindFirstRadio.argtypes = [c.POINTER(w.DWORD),c.POINTER(w.HANDLE)]
    bt.BluetoothFindFirstRadio.restype = w.HANDLE
    bt.BluetoothFindNextRadio.argtypes = [w.HANDLE,c.POINTER(w.HANDLE)]
    bt.BluetoothFindRadioClose.argtypes = [w.HANDLE]
    bt.BluetoothFindFirstDevice.argtypes = [c.POINTER(Search),c.POINTER(Device)]
    bt.BluetoothFindFirstDevice.restype = w.HANDLE
    bt.BluetoothFindNextDevice.argtypes = [w.HANDLE,c.POINTER(Device)]
    bt.BluetoothFindDeviceClose.argtypes = [w.HANDLE]
    return bt


@contextmanager
def _radios(bt):
    kernel = c.WinDLL('kernel32',use_last_error=True)
    kernel.CloseHandle.argtypes = [w.HANDLE]
    radio = w.HANDLE()
    handle = bt.BluetoothFindFirstRadio(c.byref(w.DWORD(c.sizeof(w.DWORD))),c.byref(radio))
    if not handle:
        raise c.WinError(c.get_last_error())
    handles = [radio.value]
    try:
        while bt.BluetoothFindNextRadio(handle,c.byref(radio)):
            handles.append(radio.value)
        yield handles
    finally:
        for item in handles:
            kernel.CloseHandle(item)
        bt.BluetoothFindRadioClose(handle)


def _devices(bt,radio):
    params = Search(c.sizeof(Search),True,True,False,True,False,0,radio)
    dev = Device(c.sizeof(Device))
    handle = bt.BluetoothFindFirstDevice(c.byref(params),c.byref(dev))
    if not handle:
        error = c.get_last_error()
        if error not in (0,259,1168):
            raise c.WinError(error)
        return []
    rows = []
    try:
        while True:
            if (dev.cod >> 8) & 31 == 4:
                mac = dev.address.to_bytes(8,'big')[-6:].hex(':')
                rows.append(dict(name=dev.name or mac,address=mac,connected=bool(dev.connected)))
            if not bt.BluetoothFindNextDevice(handle,c.byref(dev)):
                break
    finally:
        bt.BluetoothFindDeviceClose(handle)
    return rows


def audio_devices():
    bt = _api()
    with _radios(bt) as radios:
        return [row for radio in radios for row in _devices(bt,radio)]


def _drop(radio,address):
    io = c.WinDLL('kernel32',use_last_error=True).DeviceIoControl
    io.argtypes = [w.HANDLE,w.DWORD,c.c_void_p,w.DWORD,c.c_void_p,w.DWORD,c.POINTER(w.DWORD),c.c_void_p]
    addr = c.c_uint64(int(address.replace(':',''),16))
    # IOCTL_BTH_DISCONNECT_DEVICE (bthioctl.h) takes one BTH_ADDR.
    if not io(radio,0x41000c,c.byref(addr),c.sizeof(addr),None,0,c.byref(w.DWORD()),None):
        raise c.WinError(c.get_last_error())


def disconnect_audio(address):
    if not isinstance(address,str) or not re.fullmatch(r'(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}',address):
        return dict(ok=False,error='블루투스 주소를 확인하세요.')
    address = address.lower()
    bt = _api()
    with _radios(bt) as radios:
        for radio in radios:
            if any(d['address']==address and d['connected'] for d in _devices(bt,radio)):
                _drop(radio,address)
                break
        else:
            return dict(ok=False,error='현재 연결된 오디오 장치가 아닙니다.')
    for _ in range(10):
        time.sleep(.3)
        if not any(d['address']==address and d['connected'] for d in audio_devices()):
            return dict(ok=True)
    return dict(ok=False,error='아직 연결 중입니다. Windows 연결 관리에서 확인하세요.')
