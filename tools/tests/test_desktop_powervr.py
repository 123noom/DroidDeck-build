import os
from pathlib import Path
import subprocess
import tempfile
import unittest


DESKTOP = (Path(__file__).resolve().parents[1] / 'linuxfs/desktop/droiddeck-desktop').read_text()
START = 'if [ "$(cat /usr/share/droiddeck/kwin-compositor 2>/dev/null)" = opengl ]; then'
# 必须截到 watchdog 被 kill 之后再收尾：脚本里 startplasma 前面起了后台循环（守护 plasmashell），
# 后面才 kill。只截到 startplasma 会让后台循环挂着、bash 不退出 → 测试 5 秒超时误报。
LAUNCH = '''dbus-run-session -- startplasma-wayland
rc=$?
kill "$DD_WATCHDOG" 2>/dev/null'''
STUBS = '''
pipewire() { return 0; }
dbus-run-session() { sh -c 'echo "kopper:${LIBGL_KOPPER_DISABLE:-on}"'; }
'''


class DesktopPowerVrTest(unittest.TestCase):
    def kopper_at_plasma_launch(self, gl_present):
        segment = DESKTOP[DESKTOP.index(START):DESKTOP.index(LAUNCH) + len(LAUNCH)]
        with tempfile.TemporaryDirectory() as run:
            segment = (segment.replace(START, 'if true; then')
                       .replace('/usr/local/bin/droiddeck-pipewire', 'pipewire')
                       .replace('/run/droiddeck', run)
                       # 后台看守里全是 sleep（20/18/10）。kill "$DD_WATCHDOG" 只杀子 shell 本身，
                       # 里面的 sleep 是孙进程、活得好好的 → bash 等它就绪 → 5 秒超时误报。
                       # 这个测试只关心「启动那一刻 kopper 是开是关」，把 sleep 抹掉最干净。
                       .replace('sleep 20', 'true')
                       .replace('sleep 18', 'true')
                       .replace('sleep 10', 'true'))
            environment = {key: value for key, value in os.environ.items()
                           if key not in ('DD_STEAM_GL_PRESENT', 'LIBGL_KOPPER_DISABLE')}
            if gl_present is not None:
                environment['DD_STEAM_GL_PRESENT'] = gl_present
            result = subprocess.run(['bash', '-c', STUBS + segment], env=environment,
                                    capture_output=True, text=True, timeout=5)
        self.assertEqual(0, result.returncode, result.stderr)
        return result.stdout.strip().splitlines()[-1]

    def test_system_powervr_plasma_starts_with_kopper_off(self):
        self.assertEqual('kopper:true', self.kopper_at_plasma_launch('1'))

    def test_other_drivers_start_plasma_with_kopper(self):
        self.assertEqual('kopper:on', self.kopper_at_plasma_launch(None))
        self.assertEqual('kopper:on', self.kopper_at_plasma_launch('0'))


if __name__ == '__main__':
    unittest.main()
