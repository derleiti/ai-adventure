package me.ailinux.adventure;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import java.util.HashMap;
import java.util.HashSet;

final class GameAudio {
    private final Context context;
    private final SoundPool pool;
    private final HashMap<String,Integer> samples = new HashMap<>();
    private final HashSet<Integer> ready = new HashSet<>();
    private MediaPlayer music;
    private int track;
    private boolean active;
    float musicVolume, effectsVolume;
    GameAudio(Context context, SharedPreferences prefs) {
        this.context = context;
        musicVolume = prefs.getFloat("music_volume", .22f);
        effectsVolume = prefs.getFloat("effects_volume", .45f);
        AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes).build();
        pool.setOnLoadCompleteListener((p,id,status) -> { if(status == 0) ready.add(id); });
        String[] names = {"fire","ice","mend","embers","coins","click","hit","critical","miss","heal","loot","room","campfire","coin","scroll","feast"};
        int[] ids = {R.raw.sfx_fire,R.raw.sfx_ice,R.raw.sfx_mend,R.raw.sfx_embers,R.raw.sfx_coins,R.raw.sfx_click,R.raw.sfx_hit,R.raw.sfx_critical,R.raw.sfx_miss,R.raw.sfx_heal,R.raw.sfx_loot,R.raw.sfx_room,R.raw.sfx_campfire,R.raw.sfx_coin,R.raw.sfx_scroll,R.raw.sfx_feast};
        for(int i=0;i<names.length;i++) samples.put(names[i],pool.load(context,ids[i],1));
    }
    void play(String name) {
        Integer id = samples.get(name);
        if(active && effectsVolume > 0 && id != null && ready.contains(id))
            pool.play(id,effectsVolume,effectsVolume,1,0,1f);
    }
    void update(GameState g) {
        int wanted = g.finished ? R.raw.music_defeat
            : g.camp.campOpen ? R.raw.music_shrine
            : "trader".equals(g.encounter) ? R.raw.music_shop
            : "shrine".equals(g.encounter) ? R.raw.music_shrine
            : g.fighting() ? ("boss".equals(g.roomKind) ? R.raw.music_boss : R.raw.music_battle)
            : R.raw.music_dungeon;
        if(!active || musicVolume <= 0) { stopMusic(); return; }
        if(track != wanted || music == null) {
            stopMusic();
            try {
                music = MediaPlayer.create(context,wanted);
                if(music != null) {
                    track = wanted;
                    music.setLooping(!g.finished);
                    music.setVolume(musicVolume,musicVolume);
                    music.start();
                }
            } catch(RuntimeException e) { stopMusic(); }
        } else music.setVolume(musicVolume,musicVolume);
    }
    void resume(GameState g) { active=true; pool.autoResume(); update(g); }
    void pause() { active=false; pool.autoPause(); stopMusic(); }
    private void stopMusic() { if(music!=null) { music.release(); music=null; } track=0; }
    void close() { pause(); pool.release(); }
}
