"""Shared binary UDP packet specification for NovaRestrain.

Packet layout (16 bytes, little-endian, struct format '<BIhhhhBBB'):
  Offset  Size  Type    Field     Range / Description
  0       1     uint8   mode      0 = Xbox 360, 1 = PlayStation
  1       4     uint32  buttons   Button bitmask (see Button enum)
  5       2     int16   lx        Left Stick X  (-32768 = Left,  +32767 = Right)
  7       2     int16   ly        Left Stick Y  (-32768 = Down,  +32767 = Up)
  9       2     int16   rx        Right Stick X (-32768 = Left,  +32767 = Right)
  11      2     int16   ry        Right Stick Y (-32768 = Down,  +32767 = Up)
  13      1     uint8   lt        Left Trigger / L2  (0..255)
  14      1     uint8   rt        Right Trigger / R2 (0..255)
  15      1     uint8   seq       Wrapping sequence counter (0..255)
"""

from __future__ import annotations

import struct
from dataclasses import dataclass
from enum import IntEnum, IntFlag

DEFAULT_PORT = 5555
PACKET_FORMAT = "<BIhhhhBBB"
PACKET_SIZE = struct.calcsize(PACKET_FORMAT)  # 16 bytes


class ControllerMode(IntEnum):
    XBOX_360 = 0
    PLAYSTATION = 1


class Button(IntFlag):
    A = 1 << 0          # Cross
    B = 1 << 1          # Circle
    X = 1 << 2          # Square
    Y = 1 << 3          # Triangle
    LB = 1 << 4         # L1
    RB = 1 << 5         # R1
    L3 = 1 << 6         # Left Stick Click
    R3 = 1 << 7         # Right Stick Click
    START = 1 << 8      # Menu / Options
    BACK = 1 << 9       # View / Share / Create
    GUIDE = 1 << 10     # Xbox / PS
    DPAD_UP = 1 << 11
    DPAD_DOWN = 1 << 12
    DPAD_LEFT = 1 << 13
    DPAD_RIGHT = 1 << 14


def clamp_int16(value: int) -> int:
    return max(-32768, min(32767, int(value)))


def clamp_uint8(value: int) -> int:
    return max(0, min(255, int(value)))


def float_to_int16(value: float) -> int:
    """Convert normalized stick axis [-1.0, 1.0] to signed int16 [-32768, 32767]."""
    clamped = max(-1.0, min(1.0, float(value)))
    if clamped >= 0.0:
        return int(round(clamped * 32767))
    return int(round(clamped * 32768))


def float_to_uint8(value: float) -> int:
    """Convert normalized trigger [0.0, 1.0] to uint8 [0, 255]."""
    clamped = max(0.0, min(1.0, float(value)))
    return int(round(clamped * 255))


@dataclass(slots=True)
class ControllerState:
    mode: int = ControllerMode.XBOX_360
    buttons: int = 0
    lx: int = 0
    ly: int = 0
    rx: int = 0
    ry: int = 0
    lt: int = 0
    rt: int = 0
    seq: int = 0

    def pack(self) -> bytes:
        return struct.pack(
            PACKET_FORMAT,
            clamp_uint8(self.mode),
            int(self.buttons) & 0xFFFFFFFF,
            clamp_int16(self.lx),
            clamp_int16(self.ly),
            clamp_int16(self.rx),
            clamp_int16(self.ry),
            clamp_uint8(self.lt),
            clamp_uint8(self.rt),
            clamp_uint8(self.seq),
        )

    @classmethod
    def unpack(cls, data: bytes) -> "ControllerState":
        if len(data) != PACKET_SIZE:
            raise ValueError(
                f"Expected {PACKET_SIZE}-byte packet, got {len(data)} bytes"
            )
        mode, buttons, lx, ly, rx, ry, lt, rt, seq = struct.unpack(
            PACKET_FORMAT, data
        )
        return cls(
            mode=mode,
            buttons=buttons,
            lx=lx,
            ly=ly,
            rx=rx,
            ry=ry,
            lt=lt,
            rt=rt,
            seq=seq,
        )
