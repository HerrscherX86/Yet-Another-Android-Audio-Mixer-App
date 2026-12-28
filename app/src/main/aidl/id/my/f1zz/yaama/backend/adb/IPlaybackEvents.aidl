package id.my.f1zz.yaama.backend.adb;
interface IPlaybackEvents {
    boolean verify(long generation, int version);
    oneway void changed(long generation);
}
