#!/usr/bin/env python3
"""Run production OGG dispatch methods with hostile native decoder test doubles."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
source = (root / 'app/src/main/java/me/yun/silk/AacCodec.java').read_text()
def method(signature):
    start = source.index('    public static ' + signature)
    brace = source.index('{', start)
    depth = 1
    end = brace + 1
    while depth:
        depth += (source[end] == '{') - (source[end] == '}')
        end += 1
    return source[start:end]

with tempfile.TemporaryDirectory(prefix='aeonlab-ogg-') as directory:
    path = Path(directory)
    (path / 'OggRegression.java').write_text('''
import java.io.*;
public class OggRegression {
    static int checks;
    static void check(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
    static class SilkCodec {
        int type = 5;
        int nativeCalls;
        int getFileType(String path) { return type; }
        int oggToSilk(String a, String b, int hz) {
            throw new AssertionError("unsafe native OGG decoder invoked");
        }
        int autoToSilk(String a, String b, int hz) { nativeCalls++; return 0; }
    }
    static int platformResult, platformCalls;
    static boolean opus;
    static boolean isOggOpusFile(String path) { return opus; }
    static int mp4ToSilk(String a, String b, SilkCodec codec, int hz) {
        platformCalls++;
        try { new FileOutputStream(b).close(); } catch (IOException e) { throw new RuntimeException(e); }
        return platformResult;
    }
''' + method('int oggToSilkCompat(') + '\n' + method('int autoToSilkCompat(') + '''
    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        SilkCodec codec = new SilkCodec();
        for (boolean opusCase : new boolean[] {false, true}) {
            opus = opusCase;
            for (int result : new int[] {0, -2801, -2802, -2803, -701, -1031}) {
                platformResult = result;
                int before = platformCalls;
                int actual = autoToSilkCompat("input.ogg", out.getPath(), codec, 24000);
                check(platformCalls == before + 1, "platform decoder runs exactly once");
                check(codec.nativeCalls == 0, "OGG never falls back to native auto decoder");
                check(actual == (result >= -2803 && result <= -2801 ? -401 : result), "result preserved");
                check(out.exists() == (result == 0), "failed partial output removed");
            }
        }
        opus = false; codec.type = 2;
        check(autoToSilkCompat("input.mp3", out.getPath(), codec, 24000) == 0, "MP3 route preserved");
        check(codec.nativeCalls == 1, "MP3 uses existing decoder");
        System.out.println("OGG safe dispatch: " + checks + " assertions passed");
    }
}
''')
    subprocess.run(['javac', '-d', directory, str(path / 'OggRegression.java')], check=True)
    subprocess.run(['java', '-cp', directory, 'OggRegression', str(path / 'out.silk')], check=True)
