package id.my.f1zz.yaama.backend.adb;
import id.my.f1zz.yaama.backend.adb.IPlaybackEvents;
interface IAudioHelper {
    int open(int version, long generation, IPlaybackEvents events);
    byte[] snapshot(long generation);
    int apply(long generation, in byte[] identity, int percent);
    boolean stop(long generation);
}
