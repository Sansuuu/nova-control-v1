"""NovaRestrain PC — Consumer Windows desktop app for virtual gamepad hosting."""

from __future__ import annotations

import os
import platform
import subprocess
import sys
import webbrowser
from collections import deque

from PySide6.QtCore import QPointF, QRectF, Qt, QTimer, Signal
from PySide6.QtGui import (
    QAction,
    QBrush,
    QColor,
    QCloseEvent,
    QFont,
    QIcon,
    QPainter,
    QPainterPath,
    QPen,
    QPixmap,
)
from PySide6.QtWidgets import (
    QApplication,
    QFrame,
    QHBoxLayout,
    QLabel,
    QMainWindow,
    QMenu,
    QMessageBox,
    QPushButton,
    QSystemTrayIcon,
    QVBoxLayout,
    QWidget,
)

from protocol import Button, ControllerMode, ControllerState
from server import NovaRestrainServer, ServerMetrics

VIGEMBUS_URL = "https://github.com/nefarius/ViGEmBus/releases/latest"


def create_app_icon() -> QIcon:
    pixmap = QPixmap(64, 64)
    pixmap.fill(Qt.GlobalColor.transparent)
    p = QPainter(pixmap)
    p.setRenderHint(QPainter.RenderHint.Antialiasing)

    p.setBrush(QColor("#0A0D14"))
    p.setPen(QPen(QColor("#4DA3FF"), 3))
    p.drawRoundedRect(4, 4, 56, 56, 14, 14)

    # Gamepad silhouette
    path = QPainterPath()
    path.moveTo(20, 22)
    path.lineTo(44, 22)
    path.cubicTo(50, 22, 53, 28, 54, 38)
    path.cubicTo(54, 44, 50, 48, 45, 46)
    path.lineTo(39, 39)
    path.lineTo(25, 39)
    path.lineTo(19, 46)
    path.cubicTo(14, 48, 10, 44, 10, 38)
    path.cubicTo(11, 28, 14, 22, 20, 22)
    p.setBrush(QColor("#1B2436"))
    p.setPen(QPen(QColor("#4DA3FF"), 2))
    p.drawPath(path)

    # D-pad & face dots
    p.setPen(Qt.PenStyle.NoPen)
    p.setBrush(QColor("#EAF0FA"))
    p.drawRect(19, 27, 3, 9)
    p.drawRect(16, 30, 9, 3)

    p.setBrush(QColor("#2ECC71"))
    p.drawEllipse(42, 33, 4, 4)
    p.setBrush(QColor("#E74C3C"))
    p.drawEllipse(46, 29, 4, 4)
    p.setBrush(QColor("#3498DB"))
    p.drawEllipse(38, 29, 4, 4)
    p.setBrush(QColor("#F1C40F"))
    p.drawEllipse(42, 25, 4, 4)
    p.end()
    return QIcon(pixmap)


def is_vigembus_installed() -> bool:
    if platform.system() != "Windows":
        return True
    try:
        res = subprocess.run(
            ["sc.exe", "query", "ViGEmBus"],
            capture_output=True,
            text=True,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            timeout=3,
        )
        return res.returncode == 0
    except Exception:
        return False


class ControllerVisualizer(QWidget):
    """Live 30fps gamepad state preview (sticks, triggers, D-pad, face & shoulder buttons)."""

    def __init__(self, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self.setMinimumHeight(210)
        self._state = ControllerState()
        self._connected = False

    def update_state(self, state: ControllerState, connected: bool) -> None:
        self._state = state
        self._connected = connected
        self.update()

    @staticmethod
    def _norm(val: int) -> float:
        return val / 32767.0 if val >= 0 else val / 32768.0

    def paintEvent(self, _event) -> None:
        p = QPainter(self)
        p.setRenderHint(QPainter.RenderHint.Antialiasing)

        w = float(self.width())
        h = float(self.height())
        is_ps = self._state.mode == ControllerMode.PLAYSTATION
        accent = QColor("#4DA3FF") if is_ps else QColor("#2ECC71")

        # Card surface
        p.setBrush(QColor("#111722"))
        p.setPen(QPen(QColor("#263044"), 1.5))
        p.drawRoundedRect(1, 1, w - 2, h - 2, 14, 14)

        btns = self._state.buttons

        # Top trigger bars & bumpers
        self._draw_trigger(p, 24, 16, 110, 14, "L2" if is_ps else "LT", self._state.lt / 255.0, accent)
        self._draw_bumper(p, 144, 14, 62, 22, "L1" if is_ps else "LB", bool(btns & Button.LB), accent)

        self._draw_bumper(p, w - 206, 14, 62, 22, "R1" if is_ps else "RB", bool(btns & Button.RB), accent)
        self._draw_trigger(p, w - 134, 16, 110, 14, "R2" if is_ps else "RT", self._state.rt / 255.0, accent)

        # Left & Right Sticks + D-Pad + Face Buttons
        lx = self._norm(self._state.lx)
        ly = self._norm(self._state.ly)
        rx = self._norm(self._state.rx)
        ry = self._norm(self._state.ry)

        if is_ps:
            self._draw_dpad(p, 90, 96, 36, btns, accent)
            self._draw_stick(p, 185, 144, 34, lx, ly, bool(btns & Button.L3), "L", accent)
            self._draw_stick(p, w - 185, 144, 34, rx, ry, bool(btns & Button.R3), "R", accent)
            self._draw_face_buttons(p, w - 90, 96, 40, btns, is_ps=True)
        else:
            self._draw_stick(p, 90, 100, 36, lx, ly, bool(btns & Button.L3), "LS", accent)
            self._draw_dpad(p, 185, 146, 32, btns, accent)
            self._draw_face_buttons(p, w - 90, 100, 40, btns, is_ps=False)
            self._draw_stick(p, w - 185, 146, 32, rx, ry, bool(btns & Button.R3), "RS", accent)

        # Center system buttons
        cx = w / 2.0
        self._draw_pill(p, cx - 72, 92, 56, 24, "CREATE" if is_ps else "VIEW", bool(btns & Button.BACK), accent)
        self._draw_pill(p, cx + 16, 92, 56, 24, "OPT" if is_ps else "MENU", bool(btns & Button.START), accent)
        self._draw_circle_btn(
            p, cx, 146, 19, "PS" if is_ps else "XBOX", bool(btns & Button.GUIDE), accent
        )

        # Dim overlay message when idle
        if not self._connected:
            p.setPen(QColor("#8F9BB3"))
            p.setFont(QFont("Segoe UI", 9))
            p.drawText(
                QRectF(0, h - 24, w, 20),
                Qt.AlignmentFlag.AlignCenter,
                "Connect from NovaRestrain on your phone to see live controller inputs",
            )

    def _draw_trigger(
        self, p: QPainter, x: float, y: float, w: float, h: float, label: str, ratio: float, accent: QColor
    ) -> None:
        p.setBrush(QColor("#1A2233"))
        p.setPen(QPen(QColor("#2E3A52"), 1))
        p.drawRoundedRect(QRectF(x, y, w, h), 6, 6)
        if ratio > 0.01:
            p.setBrush(accent)
            p.setPen(Qt.PenStyle.NoPen)
            p.drawRoundedRect(QRectF(x + 1, y + 1, max(4.0, (w - 2) * ratio), h - 2), 5, 5)
        p.setPen(QColor("#EAF0FA"))
        p.setFont(QFont("Segoe UI", 8, QFont.Weight.Bold))
        p.drawText(QRectF(x, y, w, h), Qt.AlignmentFlag.AlignCenter, label)

    def _draw_bumper(
        self, p: QPainter, x: float, y: float, w: float, h: float, label: str, active: bool, accent: QColor
    ) -> None:
        self._draw_pill(p, x, y, w, h, label, active, accent)

    def _draw_pill(
        self, p: QPainter, x: float, y: float, w: float, h: float, label: str, active: bool, accent: QColor
    ) -> None:
        fill = QColor(accent.red(), accent.green(), accent.blue(), 90) if active else QColor("#1A2233")
        border = accent if active else QColor("#2E3A52")
        p.setBrush(fill)
        p.setPen(QPen(border, 1.5 if active else 1))
        p.drawRoundedRect(QRectF(x, y, w, h), 8, 8)
        p.setPen(QColor("#FFFFFF") if active else QColor("#B7C4DA"))
        p.setFont(QFont("Segoe UI", 8, QFont.Weight.Bold))
        p.drawText(QRectF(x, y, w, h), Qt.AlignmentFlag.AlignCenter, label)

    def _draw_circle_btn(
        self, p: QPainter, cx: float, cy: float, r: float, label: str, active: bool, color: QColor
    ) -> None:
        fill = QColor(color.red(), color.green(), color.blue(), 95) if active else QColor("#1B2334")
        p.setBrush(fill)
        p.setPen(QPen(color if active else QColor("#323F59"), 2 if active else 1.2))
        p.drawEllipse(QPointF(cx, cy), r, r)
        p.setPen(QColor("#FFFFFF") if active else color)
        p.setFont(QFont("Segoe UI", 8, QFont.Weight.Bold))
        p.drawText(QRectF(cx - r, cy - r, r * 2, r * 2), Qt.AlignmentFlag.AlignCenter, label)

    def _draw_stick(
        self, p: QPainter, cx: float, cy: float, r: float, nx: float, ny: float, clicked: bool, label: str, accent: QColor
    ) -> None:
        p.setBrush(QColor("#0D121B"))
        p.setPen(QPen(accent if (abs(nx) > 0.05 or abs(ny) > 0.05 or clicked) else QColor("#2F3B54"), 1.5))
        p.drawEllipse(QPointF(cx, cy), r, r)

        knob_r = r * 0.44
        travel = r * 0.55
        kx = cx + nx * travel
        ky = cy - ny * travel
        p.setBrush(accent if clicked else QColor("#2A364F"))
        p.setPen(QPen(accent, 1.5))
        p.drawEllipse(QPointF(kx, ky), knob_r, knob_r)
        p.setPen(QColor("#EAF0FA"))
        p.setFont(QFont("Segoe UI", 7, QFont.Weight.Bold))
        p.drawText(QRectF(kx - knob_r, ky - knob_r, knob_r * 2, knob_r * 2), Qt.AlignmentFlag.AlignCenter, label)

    def _draw_dpad(
        self, p: QPainter, cx: float, cy: float, r: float, btns: int, accent: QColor
    ) -> None:
        arm = r * 0.36
        p.setBrush(QColor("#1A2233"))
        p.setPen(QPen(QColor("#2F3B54"), 1))
        p.drawRoundedRect(QRectF(cx - arm, cy - r, arm * 2, r * 2), 4, 4)
        p.drawRoundedRect(QRectF(cx - r, cy - arm, r * 2, arm * 2), 4, 4)

        p.setPen(Qt.PenStyle.NoPen)
        p.setBrush(accent)
        if btns & Button.DPAD_UP:
            p.drawRoundedRect(QRectF(cx - arm + 2, cy - r + 2, arm * 2 - 4, r - arm), 3, 3)
        if btns & Button.DPAD_DOWN:
            p.drawRoundedRect(QRectF(cx - arm + 2, cy + arm - 2, arm * 2 - 4, r - arm), 3, 3)
        if btns & Button.DPAD_LEFT:
            p.drawRoundedRect(QRectF(cx - r + 2, cy - arm + 2, r - arm, arm * 2 - 4), 3, 3)
        if btns & Button.DPAD_RIGHT:
            p.drawRoundedRect(QRectF(cx + arm - 2, cy - arm + 2, r - arm, arm * 2 - 4), 3, 3)

    def _draw_face_buttons(
        self, p: QPainter, cx: float, cy: float, spread: float, btns: int, is_ps: bool
    ) -> None:
        br = 15.0
        if is_ps:
            specs = [
                (cx, cy - spread, "△", Button.Y, QColor("#4EE1A0")),
                (cx - spread, cy, "□", Button.X, QColor("#D97BFF")),
                (cx + spread, cy, "○", Button.B, QColor("#FF6B6B")),
                (cx, cy + spread, "✕", Button.A, QColor("#6BA4FF")),
            ]
        else:
            specs = [
                (cx, cy - spread, "Y", Button.Y, QColor("#F1C40F")),
                (cx - spread, cy, "X", Button.X, QColor("#3498DB")),
                (cx + spread, cy, "B", Button.B, QColor("#E74C3C")),
                (cx, cy + spread, "A", Button.A, QColor("#2ECC71")),
            ]
        for bx, by, lbl, bit, col in specs:
            self._draw_circle_btn(p, bx, by, br, lbl, bool(btns & bit), col)


class NovaRestrainWindow(QMainWindow):
    log_signal = Signal(str)

    def __init__(self) -> None:
        super().__init__()
        self.setWindowTitle("NovaRestrain PC")
        self.setFixedSize(760, 500)
        self._app_icon = create_app_icon()
        self.setWindowIcon(self._app_icon)

        self._logs: deque[str] = deque(maxlen=40)
        self._server: NovaRestrainServer | None = None
        self._quitting = False

        self.log_signal.connect(self._append_log)
        self._build_ui()
        self._setup_tray()

        self._timer = QTimer(self)
        self._timer.setInterval(33)  # ~30fps live preview
        self._timer.timeout.connect(self._refresh_ui)
        self._timer.start()

        self._start_server()

    def _build_ui(self) -> None:
        self.setStyleSheet(
            """
            QMainWindow, QWidget {
                background-color: #0A0D14;
                color: #EAF0FA;
                font-family: 'Segoe UI', sans-serif;
            }
            QFrame#Card {
                background-color: #131823;
                border: 1px solid #263044;
                border-radius: 14px;
            }
            QPushButton {
                background-color: #1B2436;
                border: 1px solid #2F3C56;
                border-radius: 9px;
                padding: 7px 14px;
                font-weight: 600;
                color: #EAF0FA;
            }
            QPushButton:hover {
                background-color: #243047;
            }
            QPushButton#Primary {
                background-color: #2ECC71;
                border: none;
                color: #071018;
            }
            QPushButton#Primary:hover {
                background-color: #39DA7E;
            }
            QPushButton#Danger {
                background-color: #3A1820;
                border: 1px solid #E74C3C;
                color: #FFB4AB;
            }
            """
        )

        central = QWidget(self)
        self.setCentralWidget(central)
        root = QVBoxLayout(central)
        root.setContentsMargins(18, 16, 18, 16)
        root.setSpacing(12)

        # Header row
        header = QHBoxLayout()
        title_col = QVBoxLayout()
        title_col.setSpacing(2)
        title = QLabel("NovaRestrain PC")
        title.setFont(QFont("Segoe UI", 16, QFont.Weight.Bold))
        subtitle = QLabel("Virtual Xbox 360 & DualSense Receiver (Wi-Fi + USB)")
        subtitle.setStyleSheet("color: #8F9BB3; font-size: 12px;")
        title_col.addWidget(title)
        title_col.addWidget(subtitle)
        header.addLayout(title_col)
        header.addStretch()

        self.status_badge = QLabel("Starting…")
        self.status_badge.setStyleSheet(
            "background-color: #1B2436; border: 1px solid #2F3C56; "
            "border-radius: 12px; padding: 6px 12px; font-weight: 600; font-size: 12px;"
        )
        header.addWidget(self.status_badge)

        self.toggle_btn = QPushButton("Stop Server")
        self.toggle_btn.setObjectName("Danger")
        self.toggle_btn.clicked.connect(self._toggle_server)
        header.addWidget(self.toggle_btn)

        hide_btn = QPushButton("Hide to Tray")
        hide_btn.clicked.connect(self.hide)
        header.addWidget(hide_btn)
        root.addLayout(header)

        # Info & Quick Setup Card
        card = QFrame()
        card.setObjectName("Card")
        card_layout = QHBoxLayout(card)
        card_layout.setContentsMargins(14, 10, 14, 10)
        card_layout.setSpacing(14)

        pc_col = QVBoxLayout()
        pc_col.setSpacing(2)
        pc_lbl = QLabel(f"PC Name: {os.environ.get('COMPUTERNAME', 'PC')}")
        pc_lbl.setFont(QFont("Segoe UI", 11, QFont.Weight.Bold))
        hint_lbl = QLabel(
            "Open NovaRestrain on your phone, select Wi-Fi or USB Cable, and tap this PC name."
        )
        hint_lbl.setStyleSheet("color: #8F9BB3; font-size: 11px;")
        pc_col.addWidget(pc_lbl)
        pc_col.addWidget(hint_lbl)
        card_layout.addLayout(pc_col)
        card_layout.addStretch()

        self.driver_btn = QPushButton("ViGEmBus Ready")
        self.driver_btn.clicked.connect(self._on_driver_click)
        card_layout.addWidget(self.driver_btn)

        root.addWidget(card)

        # Live controller visualizer
        self.visualizer = ControllerVisualizer()
        root.addWidget(self.visualizer, stretch=1)

        # Compact status log footer
        self.log_label = QLabel("Ready.")
        self.log_label.setStyleSheet("color: #8F9BB3; font-size: 11px;")
        root.addWidget(self.log_label)

        self._refresh_driver_badge()

    def _setup_tray(self) -> None:
        self._tray = QSystemTrayIcon(self._app_icon, self)
        menu = QMenu()
        open_act = QAction("Open NovaRestrain", self)
        open_act.triggered.connect(self._show_window)
        quit_act = QAction("Quit", self)
        quit_act.triggered.connect(self._quit_app)
        menu.addAction(open_act)
        menu.addSeparator()
        menu.addAction(quit_act)
        self._tray.setContextMenu(menu)
        self._tray.activated.connect(self._on_tray_activated)
        self._tray.setToolTip("NovaRestrain PC — Virtual Gamepad Server")
        self._tray.show()

    def _show_window(self) -> None:
        self.showNormal()
        self.activateWindow()

    def _on_tray_activated(self, reason) -> None:
        if reason == QSystemTrayIcon.ActivationReason.DoubleClick:
            self._show_window()

    def _quit_app(self) -> None:
        self._quitting = True
        self._stop_server()
        self._tray.hide()
        QApplication.quit()

    def closeEvent(self, event: QCloseEvent) -> None:
        if not self._quitting and QSystemTrayIcon.isSystemTrayAvailable():
            event.ignore()
            self.hide()
            self._tray.showMessage(
                "NovaRestrain PC",
                "Still running in the system tray while you play.",
                QSystemTrayIcon.MessageIcon.Information,
                2000,
            )
            return
        self._stop_server()
        super().closeEvent(event)

    def _refresh_driver_badge(self) -> None:
        ok = is_vigembus_installed()
        if ok:
            self.driver_btn.setText("ViGEmBus Ready")
            self.driver_btn.setStyleSheet(
                "background-color: #132C20; border: 1px solid #2ECC71; color: #7BF0AD;"
            )
        else:
            self.driver_btn.setText("Install ViGEmBus")
            self.driver_btn.setStyleSheet(
                "background-color: #3A2512; border: 1px solid #F39C12; color: #FFD28A;"
            )

    def _on_driver_click(self) -> None:
        self._refresh_driver_badge()
        if not is_vigembus_installed():
            webbrowser.open(VIGEMBUS_URL)
        else:
            QMessageBox.information(
                self,
                "ViGEmBus Ready",
                "The ViGEmBus virtual controller driver is installed and running.",
            )

    def _append_log(self, msg: str) -> None:
        self._logs.append(msg)
        self.log_label.setText(msg)

    def _start_server(self) -> None:
        if self._server is not None:
            return
        srv = NovaRestrainServer(
            quiet=True,
            on_log=lambda m: self.log_signal.emit(m),
        )
        try:
            srv.start()
        except Exception as exc:
            self.status_badge.setText("Driver / Port Error")
            self.status_badge.setStyleSheet(
                "background-color: #3A161B; border: 1px solid #E74C3C; "
                "border-radius: 12px; padding: 6px 12px; color: #FFB4AB; font-weight: 600;"
            )
            self.toggle_btn.setText("Start Server")
            self.toggle_btn.setObjectName("Primary")
            self.toggle_btn.style().polish(self.toggle_btn)
            self._append_log(str(exc))
            return

        self._server = srv
        self.toggle_btn.setText("Stop Server")
        self.toggle_btn.setObjectName("Danger")
        self.toggle_btn.style().polish(self.toggle_btn)
        self._append_log("Server listening on Wi-Fi & USB.")

    def _stop_server(self) -> None:
        if self._server is not None:
            self._server.stop()
            self._server = None
        self.toggle_btn.setText("Start Server")
        self.toggle_btn.setObjectName("Primary")
        self.toggle_btn.style().polish(self.toggle_btn)
        self._append_log("Server stopped.")

    def _toggle_server(self) -> None:
        if self._server is not None:
            self._stop_server()
        else:
            self._start_server()

    def _refresh_ui(self) -> None:
        if self._server is None:
            self.status_badge.setText("Stopped")
            self.status_badge.setStyleSheet(
                "background-color: #1B2436; border: 1px solid #2F3C56; "
                "border-radius: 12px; padding: 6px 12px; color: #8F9BB3; font-weight: 600;"
            )
            self.visualizer.update_state(ControllerState(), False)
            return

        metrics, state = self._server.get_snapshot()
        self.visualizer.update_state(state, metrics.connected)

        if metrics.connected:
            mode_str = "PS5 DualSense" if metrics.mode == ControllerMode.PLAYSTATION else "Xbox 360"
            rate_str = f"{metrics.packets_per_sec:.0f} Hz" if metrics.packets_per_sec > 0 else "Live"
            self.status_badge.setText(f"Connected • {mode_str} • {rate_str}")
            self.status_badge.setStyleSheet(
                "background-color: #132C20; border: 1px solid #2ECC71; "
                "border-radius: 12px; padding: 6px 12px; color: #7BF0AD; font-weight: 600;"
            )
        else:
            self.status_badge.setText("Waiting for Phone (Wi-Fi / USB)")
            self.status_badge.setStyleSheet(
                "background-color: #1B2436; border: 1px solid #4DA3FF; "
                "border-radius: 12px; padding: 6px 12px; color: #A6D0FF; font-weight: 600;"
            )


def main() -> int:
    app = QApplication(sys.argv)
    app.setQuitOnLastWindowClosed(False)
    win = NovaRestrainWindow()
    win.show()
    return app.exec()


if __name__ == "__main__":
    raise SystemExit(main())
