package io.github.steffenbb.lanterntv.core.media

import io.github.steffenbb.lanterntv.api.model.Trailer

/** What a muted trailer preview plays. */
sealed interface PreviewSource {
    /** A local trailer extra, played by content id through a Silo playback session. */
    data class Silo(val contentId: String) : PreviewSource

    /** A YouTube video, in YouTube's own embedded player (nothing is downloaded or stored). */
    data class YouTube(val key: String) : PreviewSource
}

/**
 * Which trailer a card's preview plays, and when previews may play at all.
 *
 * Order: the local trailer when the app can play it inline ([siloInline];
 * not yet: Silo streams need a full playback session, see
 * docs/lantern/trailers-and-themes.md), then the title's YouTube trailer
 * through YouTube's embedded player when "Trailere fra YouTube" is on.
 */
object TrailerPreviews {
    /** The settle time before a preview starts (design.md: 1.5 s on a tile). */
    const val START_DELAY_MS = 1_500L

    /** The fade-in once the video plays. */
    const val FADE_IN_MS = 500

    /** The app's id: YouTube's embed must be identified by an `https://<application id>` Referer. */
    const val EMBED_ORIGIN = "https://io.github.steffenbb.lanterntv"

    private val YouTubeKey = Regex("^[A-Za-z0-9_-]{11}$")

    fun isYouTubeKey(key: String?): Boolean = key != null && YouTubeKey.matches(key)

    fun source(preview: Trailer?, youtubeAllowed: Boolean, siloInline: Boolean = false): PreviewSource? {
        preview ?: return null
        val local = preview.contentId?.takeIf { it.isNotBlank() }
        if (siloInline && local != null) return PreviewSource.Silo(local)
        val key = preview.previewYouTubeKey?.trim()
        if (youtubeAllowed && isYouTubeKey(key)) return PreviewSource.YouTube(key!!)
        return null
    }

    /**
     * Phone and tablet: the hero previews only when the setting is on, not in
     * Calm mode, not on a low-RAM device and not on a metered network (mobile
     * data), so a phone never spends a data plan on autoplay.
     */
    fun phoneAllowed(youtubeSetting: Boolean, calm: Boolean, lowRam: Boolean, metered: Boolean): Boolean =
        youtubeSetting && !calm && !lowRam && !metered

    /**
     * The page YouTube's IFrame Player API runs in: muted, autoplaying, no
     * controls, looping, filling (and cropping to) the view. The page reports
     * the player's state to the app through `Hyg.state(n)` / `Hyg.error(n)`.
     */
    fun embedHtml(key: String): String {
        require(isYouTubeKey(key)) { "Not a YouTube video id" }
        return """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
html,body{margin:0;height:100%;background:#000;overflow:hidden}
#wrap{position:absolute;left:0;top:0;width:100%;height:100%}
#wrap iframe{width:100%;height:100%;border:0}
</style></head><body><div id="wrap"><div id="p"></div></div>
<script>
function fit(){var W=window.innerWidth,H=window.innerHeight;if(!(W>0&&H>0))return;var cw=W,ch=W*9/16;if(ch<H){ch=H;cw=H*16/9;}var s=document.getElementById('wrap').style;s.width=cw+'px';s.height=ch+'px';s.left=((W-cw)/2)+'px';s.top=((H-ch)/2)+'px';}
window.addEventListener('resize',fit);fit();
var tag=document.createElement('script');tag.src='https://www.youtube.com/iframe_api';document.head.appendChild(tag);
function onYouTubeIframeAPIReady(){
  new YT.Player('p',{width:'100%',height:'100%',videoId:'$key',
    playerVars:{autoplay:1,mute:1,controls:0,disablekb:1,fs:0,iv_load_policy:3,rel:0,playsinline:1,loop:1,playlist:'$key',origin:'$EMBED_ORIGIN'},
    events:{
      onReady:function(e){e.target.mute();e.target.playVideo();},
      onStateChange:function(e){if(window.Hyg)Hyg.state(e.data);},
      onError:function(e){if(window.Hyg)Hyg.error(e.data);},
      onAutoplayBlocked:function(){if(window.Hyg)Hyg.error(-1);}
    }});
}
</script></body></html>
        """.trimIndent()
    }

    /** How long a preview's sound takes to fade in, once the video plays. */
    const val SOUND_FADE_MS = 2_500

    /** The volume the sound fades in to (YouTube's 0–100). */
    const val SOUND_VOLUME = 70

    /** A title page's YouTube theme song: quieter, under the page. */
    const val THEME_VOLUME = 35

    /**
     * The page of the screen's one pooled player: YouTube's IFrame Player API
     * with no video yet, muted, no controls. The app switches videos with
     * `hygLoad(id, sound)` (`loadVideoById`), pauses with `hygPause()`,
     * resumes with `hygPlay()` and stops with `hygStop()`, so moving from
     * title to title never builds a new player. Each state and error is
     * reported with the video it belongs to: `Hyg.state(n, id)` /
     * `Hyg.error(n, id)`. A video that ends starts again (the preview loops).
     *
     * The video covers the view (cropped, centred) at sizes worked out in
     * pixels by `hygFit(w, h)`, which the app calls with the view's size
     * whenever it changes: no CSS viewport units, which older TV WebViews get
     * wrong while the view is still being laid out. With sound, a video
     * starts muted and fades in to [SOUND_VOLUME] over [SOUND_FADE_MS] once it
     * plays.
     */
    fun pooledEmbedHtml(): String = """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
html,body{margin:0;width:100%;height:100%;background:#000;overflow:hidden}
#wrap{position:absolute;left:0;top:0;width:100%;height:100%}
#wrap iframe{position:absolute;left:0;top:0;width:100%;height:100%;border:0}
</style></head><body><div id="wrap"><div id="p"></div></div>
<script>
var player=null,ready=false,cur=null,pending=null,sound=false,target=$SOUND_VOLUME,fade=null,vw=0,vh=0;
var tag=document.createElement('script');tag.src='https://www.youtube.com/iframe_api';document.head.appendChild(tag);
function hygFit(w,h){
  if(w>0&&h>0){vw=w;vh=h;}
  var W=vw||window.innerWidth||document.documentElement.clientWidth,H=vh||window.innerHeight||document.documentElement.clientHeight;
  if(!(W>0&&H>0))return;
  var cw=W,ch=W*9/16;if(ch<H){ch=H;cw=H*16/9;}
  var s=document.getElementById('wrap').style;
  s.width=cw+'px';s.height=ch+'px';s.left=((W-cw)/2)+'px';s.top=((H-ch)/2)+'px';
}
window.addEventListener('resize',function(){hygFit();});
hygFit();
function quiet(){if(fade){clearInterval(fade);fade=null;}if(ready){player.mute();player.setVolume(0);}}
function fadeIn(){
  if(!ready||!sound||fade)return;
  var steps=Math.max(1,Math.round($SOUND_FADE_MS/100)),i=0;
  player.setVolume(0);player.unMute();
  fade=setInterval(function(){i++;player.setVolume(Math.round(target*i/steps));if(i>=steps){clearInterval(fade);fade=null;}},100);
}
function onYouTubeIframeAPIReady(){
  player=new YT.Player('p',{width:'100%',height:'100%',
    playerVars:{autoplay:0,mute:1,controls:0,disablekb:1,fs:0,iv_load_policy:3,rel:0,playsinline:1,origin:'$EMBED_ORIGIN'},
    events:{
      onReady:function(e){ready=true;e.target.mute();hygFit();if(pending){var k=pending;pending=null;hygLoad(k,sound,target);}},
      onStateChange:function(e){
        if(e.data===0&&cur){e.target.seekTo(0);e.target.playVideo();}
        if(e.data===1&&sound&&e.target.isMuted())fadeIn();
        if(window.Hyg)Hyg.state(e.data,cur||'');
      },
      onError:function(e){if(window.Hyg)Hyg.error(e.data,cur||'');},
      onAutoplayBlocked:function(){if(window.Hyg)Hyg.error(-1,cur||'');}
    }});
}
function hygLoad(k,withSound,vol){cur=k;sound=!!withSound;if(vol>0&&vol<=100)target=vol;if(!ready){pending=k;return;}quiet();hygFit();player.loadVideoById({videoId:k});}
function hygCue(k){cur=k;if(!ready){pending=null;return;}quiet();player.cueVideoById({videoId:k});}
function hygPause(){if(ready)player.pauseVideo();}
function hygPlay(){if(ready&&cur)player.playVideo();}
function hygStop(){cur=null;pending=null;quiet();if(ready)player.stopVideo();}
</script></body></html>
    """.trimIndent()

    /** YouTube's player state "playing" (`YT.PlayerState.PLAYING`). */
    const val STATE_PLAYING = 1

    /** YouTube's player state "ended". */
    const val STATE_ENDED = 0
}
