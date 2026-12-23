package dev.ytmusictv.nativeapp.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Intent;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.speech.SpeechRecognizer;
import dev.ytmusictv.R;
import androidx.recyclerview.widget.GridLayoutManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.PixelCopy;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import android.os.Bundle;
import android.os.Parcelable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionResult;
import androidx.media3.session.SessionCommand;
import com.google.common.util.concurrent.Futures;
import java.util.EnumMap;
import androidx.media3.session.SessionToken;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.common.util.concurrent.ListenableFuture;
import dev.ytmusictv.SignInActivity;
import dev.ytmusictv.nativeapp.model.NativeTrack;
import dev.ytmusictv.nativeapp.remote.Library.Playlist;
import dev.ytmusictv.nativeapp.remote.Library.Summary;
import dev.ytmusictv.nativeapp.model.NativeSongPage;
import dev.ytmusictv.nativeapp.model.NativeCollection;
import dev.ytmusictv.nativeapp.model.NativeArtistPage;
import dev.ytmusictv.nativeapp.model.NativeAlbumPage;
import dev.ytmusictv.nativeapp.playback.NativePlaybackCommands;
import dev.ytmusictv.nativeapp.playback.NativePlaybackService;
import dev.ytmusictv.nativeapp.playback.PlaybackDiagnostics;
import dev.ytmusictv.nativeapp.provider.NativeMusicProvider;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;

/** Real native catalogue, session controls and recycled lyrics. No Music website is loaded. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
public final class NativeTvActivity extends Activity {
    TvTheme theme;
    QuietButtons quietButtons;
    TvTheme.Face face;
    boolean largeType, sleek;
    private ThemeStore appearance;
    private PlaybackDiagnostics diagnostics;
    private TextView playbackLogsValue;
    private AppearanceDialog appearanceDialog;
    private boolean applyingAppearance;
    private enum Screen { HOME, SEARCH, ARTIST, ALBUM, NOW, QUEUE, ACCOUNT, PREFERENCES, GUIDE, FAVOURITES, PLAYLISTS }
    private enum FavouriteTarget { TV, ACCOUNT, BOTH }
    private enum SearchKind {
        SONGS, VIDEOS, ARTISTS, ALBUMS;
        boolean tracks(){return this==SONGS||this==VIDEOS;}
        NativeSongPage.Filter filter(){return this==VIDEOS?NativeSongPage.Filter.VIDEO:NativeSongPage.Filter.SONG;}
    }
    private static final int REQUEST_SIGN_IN=74,REQUEST_VOICE_PERMISSION=76;
    private static final int ARTIST_SONG_LOOKAHEAD=5;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Executor uiExecutor=command->main.post(command);
    private final ArrayDeque<NavigationState> back=new ArrayDeque<>(),forward=new ArrayDeque<>();
    private final EnumMap<Screen,View> retainedFocus=new EnumMap<>(Screen.class);
    private final ArrayList<NativeTrack> results=new ArrayList<>(),library=new ArrayList<>(),albumTracks=new ArrayList<>();
    private final ArrayList<NativeCollection> searchCollections=new ArrayList<>(),artistAlbums=new ArrayList<>();
    private NativeCollection selectedArtist,selectedAlbum;
    private SearchKind searchKind=SearchKind.SONGS;
    private boolean searchLoaded,artistLoaded,albumLoaded,albumComplete=true,artistComplete=true,restoringNavigation;
    private long browseGeneration;
    private final ArrayList<Entry> entries=new ArrayList<>(),draft=new ArrayList<>();
    private NativeMusicProvider provider,libraryProvider,likeWriter;
    private TvFavourites favourites;
    private Button heart,likedTab,favouritesTab;
    private TrackRows favouriteRows;
    private RecyclerView favouritesList;
    private TextView favouritesHint;
    private View favouritesEmpty;
    private AccountPage account;
    private AccountPage.State accountState=AccountPage.State.CHECKING;
    private NativeMusicProvider.AccountProfile profile;
    private boolean profileRequested,libraryNeedsRefresh;
    private MediaController controller;
    private ListenableFuture<MediaController> connection;
    private LinearLayout root,nav,mini,header,nowHeader,nowIdentity,nowControls;
    private NowPlayingLink artistLink,albumLink;
    private NativeTrack resolvedLinks;
    private PlayingArtist playingArtist;
    private String pendingLinkEntry="";
    private FrameLayout content,artFrame,mediaStage;
    private Button controlsHandle;
    private Dialog libraryDrawer;
    private FrameLayout mast;
    private Button mastHome,mastSearch,mastLibrary,mastQueue;
    private TextView heroKicker;
    private boolean chromeExpanded;
    private TextView status,miniTitle,time,nowTitle,queueHint,playbackState;
    private EditText search;
    private TextView searchHint,artistTitle,artistSubtitle,albumTitle,albumSubtitle,albumNotice;
    private Button songsFilter,videosFilter,artistsFilter,albumsFilter,playAlbum,nextAlbum,addAlbum,voiceButton;
    private Button artistSongsTab,artistReleasesTab,playArtist,followArtist;
    private enum HomeSection { LIKES, FAVOURITES, ARTISTS }
    private TvFollowedArtists follows;
    private Button followedTab,findArtists;
    private CollectionRows followedRows;
    private HomeSection homeSection=HomeSection.LIKES;
    private boolean showingArtistSongs,loadingArtistPlay;
    private boolean voiceInFlight,resumeAfterVoice,voiceResumeReady;
    private String voiceEntryId="";
    private NativeVoiceSearch voiceSearch;
    private AlertDialog voiceDialog;
    private TextView voiceStatus;
    private ProgressBar voiceLevel;
    private long voiceLevelAt;
    private SeekBar seek,fullscreenSeek;
    private WaveTrack seekTrack,fullscreenTrack;
    private final LongSupplier wavePosition=()->controller.getCurrentPosition();
    private boolean fullscreenSeeking;
    private Button play,miniPlay,modeButton,lyricsButton,undoButton,shuffleButton,repeatButton,reverseButton,fullScreenButton,qualityButton;
    private Button nowRepeat;
    private SleekPlayer sleekPlayer;
    private FrameLayout fullscreenOverlay;
    private Button fullscreenPlay,fullscreenRetry,fullscreenQuality;
    private AlertDialog qualityDialog;
    private int videoQuality;
    private TextView fullscreenTitle,fullscreenTime,fullscreenState;
    private boolean fullscreen,fullscreenControlsVisible,fullscreenWasPlaying,fullscreenHadError;
    private int previousSystemUi;
    private final Runnable hideFullscreenControlsTask=()->{
        if(fullscreen&&this.foreground&&qualityDialog==null&&!fullscreenSeeking&&controller!=null&&controller.isPlaying()&&!fullscreenHasError())hideFullscreenControls();
    };
    private SurfaceView video;
    private NativeArtworkView artwork;
    private CoverBackdrop coverBackdrop;
    CoverControls coverControls;
    private boolean surfaceAttached;
    private Boolean lastSentVideoVisible;
    private final Handler captureHandler=new Handler(Looper.getMainLooper());
    private boolean videoCapturePending;
    private int videoCaptureGeneration;
    private NativeLyricsPanel lyrics;
    private RecyclerView resultList,libraryList,queueList,artistList,albumList;
    private final TrackRows searchRows=new TrackRows(results),libraryRows=new TrackRows(library),albumRows=new TrackRows(albumTracks);
    private final TrackRows artistSongRows=new TrackRows(new ArrayList<>());
    private final CollectionRows collectionSearchRows=new CollectionRows(searchCollections),artistAlbumRows=new CollectionRows(artistAlbums);
    private final QueueRows queueRows=new QueueRows();
    private Screen screen=Screen.HOME;
    private NativeTrack playing;
    private boolean foreground,resumed,videoMode,lyricsShown,shuffle,background,snapshotInFlight,snapshotPending;
    private int repeat;
    private long searchGeneration,libraryGeneration;
    private String moving="",moveCurrent="",lastError="",actionError="";
    private boolean destroyed;
    private boolean seeking,debugRemote;
    private final Set<Long> heldShortcuts=new HashSet<>();
    private View okTarget;
    private long okPress;
    private final Runnable holdOk=()->finishOkHold(true);
    private final LinkedHashSet<String> artworkRepairAttempts=new LinkedHashSet<>();
    private String pendingArtworkRepair="";
    private long artworkRepairGeneration;
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(!foreground||!resumed||screen!=Screen.NOW||(fullscreen&&!fullscreenControlsVisible))return;
        updateTransport();
        if(controller!=null&&controller.isPlaying())main.postDelayed(this,500);
    }};
    private final Player.Listener playerListener=new Player.Listener(){
        @Override public void onEvents(Player player,Player.Events events){
            if(!foreground||destroyed)return;
            if(events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)&&lyricsShown)updateLyrics();
            updateTransport();requestSnapshot();scheduleClock();
        }
    };

    @Override public void onCreate(Bundle state){
        super.onCreate(state);debugRemote=(getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0;getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        appearance=new ThemeStore(this);
        diagnostics=new PlaybackDiagnostics(this);
        theme=appearance.active();face=appearance.face();largeType=appearance.large();sleek=appearance.sleek();
        if(appearance.quietButtons())quietButtons=new QuietButtons(theme);
        favourites=new TvFavourites(this);
        follows=new TvFollowedArtists(this);
        provider=new NativeMusicProvider(main,null,debugRemote);
        // Preloading must not cancel an explicit search, album lookup or artwork repair.
        playingArtist=new PlayingArtist(new NativeMusicProvider(main,null),this::updatePlayingLinks);
        libraryProvider=newLibraryProvider();
        buildUi();chromeExpanded=getPreferences(MODE_PRIVATE).getBoolean("nativeChromeExpanded",true);setChrome(chromeExpanded,false);
        if(state!=null){
            search.setText(state.getString("query",""));lyricsShown=state.getBoolean("lyrics");
            try{searchKind=SearchKind.valueOf(state.getString("searchKind","SONGS"));}catch(IllegalArgumentException ignored){}
            resultList.setAdapter(searchKind.tracks()?searchRows:collectionSearchRows);styleSearchFilters();
        }
        show(Screen.HOME,false);
        if(state!=null&&state.getBoolean("appearance"))show(Screen.PREFERENCES,true);
        loadLibrary();
    }
    private final NativeArtworkView.Loader covers=new NativeArtworkView.Loader();
    private final EnumMap<Screen,View> pages=new EnumMap<>(Screen.class);
    private final EnumMap<Screen,Button> destinations=new EnumMap<>(Screen.class);
    private final EnumMap<Screen,View> firstFocus=new EnumMap<>(Screen.class);
    private NativeArtworkView heroArt,miniArt,artistArt,albumArt;
    private TextView heroTitle,heroArtist,miniArtist,libraryHint,backgroundValue,endTime;
    private Button heroPlay,heroActions,accountButton;
    private NativeTrack featured;
    private String libraryMessage="Loading your liked songs…";

    private PlaylistPage playlists;
    private PlaylistEditor playlistEditor;
    private PhonePanel phones;
    private void buildUi(){
        root=vertical();
        if(theme==TvTheme.DYNAMIC){
            coverControls=new CoverControls();
            coverBackdrop=new CoverBackdrop(this::tintPages);
        }
        Drawable background=coverBackdrop==null?theme.backdrop(dp(590)):coverBackdrop;
        if(sleek){
            FrameLayout scene=new FrameLayout(this);
            scene.setBackground(background);
            heroArt=new NativeArtworkView(this,covers,720,0);
            heroArt.fadeAsBackdrop();
            scene.addView(heroArt,new FrameLayout.LayoutParams(dp(650),dp(336),Gravity.TOP|Gravity.END));
            scene.addView(root);
            setContentView(scene);
        }else{
            root.setBackground(background);
            setContentView(root);
        }
        header=row();
        TextView brand=NativeUi.line(this,"Music for TV",17,theme.ink);NativeUi.heading(brand);
        NativeUi.icon(brand,sleek?R.drawable.ic_sleek_mark:R.drawable.ic_music_mark,sleek?27:22,10);
        brand.setCompoundDrawableTintList(ColorStateList.valueOf(theme.accent));
        if(coverControls!=null)CoverControls.bind(brand,palette->brand.setCompoundDrawableTintList(palette.highlight));
        status=NativeUi.text(this,"Getting ready…",12,theme.muted);
        status.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);status.setMaxLines(2);
        status.setPadding(dp(15),0,0,0);
        Button connect;
        if(sleek)connect=createMast(brand);
        else{
            header.setPadding(dp(20),0,dp(20),0);
            header.addView(brand,box(-2,44));
            header.addView(status,flex(44));
            connect=add(header,"Connect phone",this::connectPhone);
            accountButton=add(header,"Account",()->show(Screen.ACCOUNT,true));
            NativeUi.icon(accountButton,R.drawable.ic_account,13,6);
            root.addView(header,box(-1,44));
        }
        phones=new PhonePanel(this,connect);
        playlistEditor=new PlaylistEditor(this);

        LinearLayout body=row();root.addView(body,flexVertical());
        nav=vertical();
        if(sleek){
            libraryDrawer=new Dialog(this,R.style.AppTheme);
            libraryDrawer.setContentView(nav);
            libraryDrawer.getWindow().setGravity(Gravity.START);
            libraryDrawer.getWindow().setBackgroundDrawable(NativeUi.shape(this,theme.panel,0,0));
            libraryDrawer.getWindow().setDimAmount(.68f);
            libraryDrawer.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            libraryDrawer.setOnKeyListener((dialog,key,event)->{
                if(key!=KeyEvent.KEYCODE_MENU)return false;
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)dialog.dismiss();
                return true;
            });
        }else body.addView(nav,box(174,-1));
        destination(Screen.HOME,"Home",R.drawable.ic_home);
        destination(Screen.SEARCH,"Search",R.drawable.ic_search);
        destination(Screen.FAVOURITES,"Favourites",R.drawable.ic_heart);
        destination(Screen.NOW,"Now Playing",R.drawable.ic_now);
        destination(Screen.QUEUE,"Queue",R.drawable.ic_queue);
        destination(Screen.ARTIST,"Artist",R.drawable.ic_artist);
        destination(Screen.ALBUM,"Album",R.drawable.ic_album);
        destination(Screen.PLAYLISTS,"Playlists",R.drawable.ic_playlist);
        nav.addView(new View(this),flexVertical());
        destination(Screen.PREFERENCES,"Preferences",R.drawable.ic_preferences);
        destination(Screen.GUIDE,"Remote Guide",R.drawable.ic_remote);
        controlsHandle=NativeUi.button(this,"Collapse",()->{
            if(sleek){libraryDrawer.dismiss();restoreQueue();}
            else setChrome(!chromeExpanded,false);
        });
        nav.addView(controlsHandle,box(-1,40));

        content=new FrameLayout(this);content.setPadding(dp(26),dp(20),dp(26),0);
        body.addView(content,flex(-1));
        pages.put(Screen.HOME,sleek?createSleekHome():createHome());pages.put(Screen.SEARCH,createSearch());
        pages.put(Screen.ARTIST,createArtist());pages.put(Screen.ALBUM,createAlbum());
        pages.put(Screen.NOW,createNow());pages.put(Screen.QUEUE,createQueue());
        pages.put(Screen.ACCOUNT,createAccount());pages.put(Screen.PREFERENCES,createPreferences());
        pages.put(Screen.GUIDE,createGuide());
        playlists=new PlaylistPage();
        pages.put(Screen.PLAYLISTS,playlists.page);

        mini=row();mini.setBackgroundColor(theme.panel);mini.setPadding(dp(20),0,dp(20),0);
        LinearLayout identity=row();
        NativeUi.focusable(identity,0,theme.card,8,0);
        identity.setPadding(dp(8),0,dp(8),0);identity.setOnClickListener(v->show(Screen.NOW,true));
        miniArt=cover(identity,36,96);
        miniTitle=NativeUi.line(this,"Choose your next listen",13,theme.ink);
        miniArtist=NativeUi.line(this,"",11,theme.muted);
        labels(identity,miniTitle,miniArtist);
        mini.addView(identity,flex(46));
        transport(mini,"Previous",R.drawable.ic_previous,32,this::previous);
        miniPlay=transport(mini,"Play",R.drawable.ic_play,30,this::togglePlay);
        transport(mini,"Next",R.drawable.ic_next,32,this::next);
        add(mini,"Lyrics",()->{lyricsShown=true;show(Screen.NOW,true);});
        add(mini,"Queue",()->show(Screen.QUEUE,true));
        root.addView(mini,box(-1,58));
        if(coverBackdrop!=null){
            for(Button button:new Button[]{accountButton,songsFilter,videosFilter,artistsFilter,albumsFilter,
                    artistSongsTab,artistReleasesTab})CoverControls.selectable(button,false);
            if(!sleek)for(Button button:new Button[]{lyricsButton,likedTab,favouritesTab,followedTab})
                CoverControls.selectable(button,false);
            CoverControls.bind(mini,palette->mini.setBackgroundColor(palette.panel));
            if(sleek)CoverControls.bind(heroKicker,palette->{
                heroKicker.setTextColor(palette.highlight);
                heroKicker.setCompoundDrawableTintList(palette.highlight);
            });
            // Only visible playback artwork can drive the theme. Browsing a row never changes it.
            for(NativeArtworkView cover:new NativeArtworkView[]{heroArt,miniArt,artwork}){
                cover.onColor(color->{
                    if(!fullscreen&&cover==themeCover())coverBackdrop.transitionTo(color);
                });
            }
        }
    }
    int coverColor(){return coverBackdrop==null?CoverColors.FALLBACK:coverBackdrop.color();}
    private NativeArtworkView themeCover(){
        return screen==Screen.HOME?heroArt:screen==Screen.NOW?artwork:miniArt;
    }
    private Button createMast(TextView brand){
        mast=new FrameLayout(this);
        header.setPadding(dp(52),0,dp(52),0);
        NativeUi.weight(brand,650);
        header.addView(brand,flex(44));
        mastHome=SleekUi.tab(this,"Home",false,()->show(Screen.HOME,true));
        mastSearch=SleekUi.tab(this,"Search",false,this::findMusic);
        mastLibrary=SleekUi.tab(this,"Library",false,this::openLibraryDrawer);
        mastQueue=SleekUi.tab(this,"Queue",false,()->show(Screen.QUEUE,true));
        for(Button b:new Button[]{mastHome,mastSearch,mastLibrary,mastQueue}){
            LinearLayout.LayoutParams p=box(-2,38);
            if(b!=mastHome)p.setMarginStart(dp(16));
            header.addView(b,p);
        }
        LinearLayout right=row();right.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        Button connect=SleekUi.icon(this,R.drawable.ic_sleek_phone,"Connect phone",this::connectPhone);
        right.addView(connect,iconBox());
        accountButton=SleekUi.icon(this,R.drawable.ic_account,"Account",()->show(Screen.ACCOUNT,true));
        NativeUi.focusable(accountButton,theme.card,theme.tint,NativeUi.PILL_RADIUS,0);
        LinearLayout.LayoutParams icon=iconBox();icon.setMarginStart(dp(14));
        right.addView(accountButton,icon);
        header.addView(right,flex(44));
        mast.addView(header,new FrameLayout.LayoutParams(-1,-1));
        status.setGravity(Gravity.CENTER);status.setMaxLines(1);
        mast.addView(status,new FrameLayout.LayoutParams(-1,dp(20),Gravity.BOTTOM));
        root.addView(mast,box(-1,86));
        return connect;
    }
    private void openLibraryDrawer(){
        hideKeyboard();
        libraryDrawer.show();
        libraryDrawer.getWindow().setLayout(dp(224),-1);
        focusTarget(destinations.getOrDefault(screen,destinations.get(Screen.HOME)));
    }
    private void destination(Screen target,String label,int icon){
        Button button=NativeUi.button(this,label,()->{
            if(sleek)libraryDrawer.dismiss();
            if(target==Screen.PLAYLISTS&&screen==target&&!playlists.id.isEmpty()){onBackPressed();return;}
            if(target==Screen.ARTIST&&selectedArtist==null){browse(SearchKind.ARTISTS);return;}
            if(target==Screen.ALBUM&&selectedAlbum==null){browse(SearchKind.ALBUMS);return;}
            if(target==Screen.SEARCH&&screen!=Screen.SEARCH)selectSearchKind(SearchKind.SONGS,false);
            show(target,true);
            if(target==Screen.ARTIST&&!artistLoaded)loadArtist();
            if(target==Screen.ALBUM&&!albumLoaded)loadAlbum();
        });
        button.setContentDescription(label);button.setTag(icon);destinations.put(target,button);
        LinearLayout.LayoutParams params=box(-1,33);params.bottomMargin=dp(4);nav.addView(button,params);
    }
    private void browse(SearchKind kind){
        show(Screen.SEARCH,true);selectSearchKind(kind,false);search.requestFocus();
        if(!search.getText().toString().trim().isEmpty())runSearch();else openKeyboard();
    }
    private void findMusic(){selectSearchKind(SearchKind.SONGS,false);show(Screen.SEARCH,true);search.requestFocus();openKeyboard();}
    private void restoreQueue(){send(NativePlaybackCommands.RESTORE,Bundle.EMPTY,"Saved queue restored. Press Play when ready.");}
    private void retryPlayback(){send(NativePlaybackCommands.RETRY,Bundle.EMPTY,"Retrying playback…");}
    private LinearLayout.LayoutParams box(int width,int height){
        return new LinearLayout.LayoutParams(width<0?width:dp(width),height<0?height:dp(height));
    }
    private LinearLayout.LayoutParams flex(int height){return new LinearLayout.LayoutParams(0,height<0?height:dp(height),1);}
    private LinearLayout.LayoutParams flexVertical(){return new LinearLayout.LayoutParams(-1,0,1);}
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setGravity(Gravity.CENTER_VERTICAL);v.setBaselineAligned(false);return v;}
    private NativeArtworkView cover(LinearLayout row,int size,int pixels){
        NativeArtworkView v=new NativeArtworkView(this,covers,pixels,size<=42?5:8);
        LinearLayout.LayoutParams p=box(size,size);p.setMarginEnd(dp(size<=42?10:14));row.addView(v,p);return v;
    }
    private void labels(LinearLayout parent,TextView title,TextView subtitle){
        LinearLayout lines=vertical();lines.setGravity(Gravity.CENTER_VERTICAL);
        lines.addView(title,box(-1,-2));subtitle.setPadding(0,dp(3),0,0);
        lines.addView(subtitle,box(-1,-2));parent.addView(lines,flex(-1));
    }
    private TextView title(String value){
        TextView v=NativeUi.line(this,value,22,theme.ink);NativeUi.heading(v);return v;
    }
    private TextView subtitle(String value){return NativeUi.line(this,value,12,theme.muted);}
    private LinearLayout pageHeader(LinearLayout page,String name,TextView sub){
        LinearLayout heading=row();labels(heading,title(name),sub);
        LinearLayout.LayoutParams bounds=box(-1,44);bounds.bottomMargin=dp(14);
        page.addView(heading,bounds);return heading;
    }
    private LinearLayout banner(LinearLayout page,int height){
        LinearLayout banner=row();banner.setPadding(dp(14),dp(14),dp(14),dp(14));
        NativeUi.surface(banner,theme.panel,12,theme.line);
        page.addView(banner,box(-1,height));return banner;
    }
    private View createSleekHome(){
        LinearLayout page=vertical();
        LinearLayout feature=vertical();
        feature.setPadding(dp(52),dp(9),0,0);
        heroKicker=NativeUi.line(this,"",12,theme.accent);
        SleekUi.kicker(heroKicker,R.drawable.ic_sleek_mark);
        feature.addView(heroKicker,box(-1,20));
        heroTitle=NativeUi.line(this,"",48,theme.ink);SleekUi.title(heroTitle);
        feature.addView(heroTitle,box(-1,62));
        heroArtist=NativeUi.line(this,"",largeType?18:12,theme.ink);
        heroArtist.setLetterSpacing(-.025f);
        feature.addView(heroArtist,box(-1,26));
        LinearLayout choices=row();
        heroPlay=NativeUi.button(this,"Open player",()->{
            if(featured==null)findMusic();
            else if(featured==playing)show(Screen.NOW,true);
            else queueTrack(featured,NativePlaybackCommands.PLAY_NOW);
        });
        NativeUi.primary(heroPlay);NativeUi.size(heroPlay,quietButtons!=null?16:15);
        NativeUi.icon(heroPlay,R.drawable.ic_now,19,8);
        heroPlay.setPadding(dp(25),0,dp(25),0);
        firstFocus.put(Screen.HOME,heroPlay);
        choices.addView(heroPlay,box(-2,quietButtons!=null?46:52));
        heroActions=SleekUi.icon(this,R.drawable.ic_sleek_more,"Track actions",()->{
            if(featured!=null)trackActions(featured);else signIn();
        });
        LinearLayout.LayoutParams moreBounds=quietButtons==null?iconBox():box(46,46);
        if(quietButtons!=null){
            moreBounds.setMarginStart(dp(12));
            int inset=(dp(46)-dp(18))/2;
            heroActions.setPadding(inset,0,inset,0);
        }
        choices.addView(heroActions,moreBounds);
        LinearLayout.LayoutParams actionBounds=box(-1,54);actionBounds.topMargin=dp(14);
        feature.addView(choices,actionBounds);
        page.addView(feature,box(510,198));
        LinearLayout tabs=row();tabs.setPadding(dp(43),0,dp(43),0);
        likedTab=SleekUi.tab(this,"Liked songs",true,()->selectHomeSection(HomeSection.LIKES));
        favouritesTab=SleekUi.tab(this,"TV favourites",true,()->selectHomeSection(HomeSection.FAVOURITES));
        followedTab=SleekUi.tab(this,"Followed artists",true,()->selectHomeSection(HomeSection.ARTISTS));
        likedTab.setSelected(true);
        for(Button tab:new Button[]{likedTab,favouritesTab,followedTab}){
            LinearLayout.LayoutParams bounds=box(-2,38);bounds.setMarginEnd(dp(8));tabs.addView(tab,bounds);
        }
        tabs.addView(new View(this),flex(1));
        findArtists=add(tabs,"Find artists",()->browse(SearchKind.ARTISTS));
        findArtists.setVisibility(View.GONE);
        tabs.addView(SleekUi.icon(this,R.drawable.ic_sleek_back,"Refresh",this::loadLibrary),iconBox());
        page.addView(tabs,box(-1,40));
        libraryHint=NativeUi.text(this,"",15,theme.muted);libraryHint.setMaxLines(3);
        libraryHint.setPadding(dp(52),0,dp(52),0);
        page.addView(libraryHint,box(-1,76));
        libraryList=recycler(libraryRows);
        libraryList.setLayoutManager(new GridLayoutManager(this,6));
        libraryList.setPadding(dp(43),dp(6),dp(43),dp(6));
        page.addView(libraryList,box(-1,200));
        updateHome();
        return page;
    }
    private View createHome(){
        LinearLayout page=vertical();
        LinearLayout actions=pageHeader(page,"Home",subtitle("Your music on this TV"));
        Button find=add(actions,"Find music",this::findMusic);NativeUi.icon(find,R.drawable.ic_search,15,8);
        firstFocus.put(Screen.HOME,find);
        NativeUi.icon(add(actions,"Refresh",this::loadLibrary),R.drawable.ic_refresh,15,8);
        add(actions,"Resume saved queue",this::restoreQueue);
        LinearLayout banner=row();
        page.addView(banner,box(-1,140));
        heroArt=cover(banner,126,288);
        LinearLayout info=vertical();info.setGravity(Gravity.CENTER_VERTICAL);
        heroTitle=NativeUi.line(this,"",largeType?38:30,theme.ink);NativeUi.heading(heroTitle);
        heroArtist=NativeUi.line(this,"",largeType?17:15,theme.muted);
        info.addView(heroTitle,box(-1,50));info.addView(heroArtist,box(-1,28));
        LinearLayout choices=row();
        heroPlay=add(choices,"Play now",()->{
            if(featured==null)findMusic();
            else if(featured==playing){show(Screen.NOW,true);if(controller!=null)controller.play();}
            else queueTrack(featured,NativePlaybackCommands.PLAY_NOW);
        });
        NativeUi.primary(heroPlay);
        heroActions=add(choices,"Track actions",()->{if(featured!=null)trackActions(featured);else signIn();});
        info.addView(choices,box(-1,44));banner.addView(info,flex(-1));
        LinearLayout tabs=row();
        likedTab=chip(tabs,"Liked Songs",()->selectHomeSection(HomeSection.LIKES));
        likedTab.setSelected(true);
        favouritesTab=chip(tabs,"TV Favourites",()->selectHomeSection(HomeSection.FAVOURITES));
        NativeUi.icon(favouritesTab,R.drawable.ic_heart,14,6);
        followedTab=chip(tabs,"Followed artists",()->selectHomeSection(HomeSection.ARTISTS));
        NativeUi.icon(followedTab,R.drawable.ic_artist,14,6);
        findArtists=add(tabs,"Find artists",()->browse(SearchKind.ARTISTS));
        findArtists.setVisibility(View.GONE);
        page.addView(tabs,box(-1,44));
        libraryHint=NativeUi.text(this,"",14,theme.muted);libraryHint.setMaxLines(3);
        page.addView(libraryHint,box(-1,66));
        libraryList=recycler(libraryRows);libraryList.setLayoutManager(new GridLayoutManager(this,4));
        page.addView(libraryList,flexVertical());updateHome();return page;
    }
    // Home and the sidebar share the same adapter. Only read the TV saves on first use.
    private TrackRows favouriteRows(){
        if(favouriteRows==null)favouriteRows=new TrackRows(favourites.tracks());
        return favouriteRows;
    }
    private void prepareFavourites(){
        if(favouritesList==null){
            LinearLayout page=vertical();
            favouritesHint=subtitle("");
            LinearLayout heading=pageHeader(page,"Favourites",favouritesHint);
            Button find=add(heading,"Find music",this::findMusic);
            NativeUi.icon(find,R.drawable.ic_search,15,8);
            firstFocus.put(Screen.FAVOURITES,find);
            LinearLayout empty=banner(page,112);
            TextView icon=subtitle("");
            NativeUi.icon(icon,R.drawable.ic_heart,44,0);
            empty.addView(icon,box(62,-1));
            labels(empty,title("No favourites yet"),subtitle("Select the heart in Now Playing to save a song here."));
            favouritesEmpty=empty;
            favouritesList=recycler(favouriteRows());
            favouritesList.setLayoutManager(new GridLayoutManager(this,sleek?6:chromeExpanded?5:6));
            page.addView(favouritesList,flexVertical());
            pages.put(Screen.FAVOURITES,page);
        }
        int count=favouriteRows.getItemCount();
        favouritesEmpty.setVisibility(count==0?View.VISIBLE:View.GONE);
        favouritesHint.setText(count==0?"Songs saved on this TV"
                :count+(count==1?" song":" songs")+" saved on this TV · Hold OK for actions");
    }
    private void selectHomeSection(HomeSection section){
        homeSection=section;
        likedTab.setSelected(section==HomeSection.LIKES);
        favouritesTab.setSelected(section==HomeSection.FAVOURITES);
        followedTab.setSelected(section==HomeSection.ARTISTS);
        findArtists.setVisibility(followedTab.isSelected()?View.VISIBLE:View.GONE);
        RecyclerView.Adapter<?> rows=libraryRows;
        if(section==HomeSection.FAVOURITES){
            rows=favouriteRows();
        }else if(section==HomeSection.ARTISTS){
            if(followedRows==null)followedRows=new CollectionRows(follows.artists());
            rows=followedRows;
        }
        if(libraryList.getAdapter()!=rows)libraryList.setAdapter(rows);
        updateHome();
        status.setText(homeStatus());
    }
    private String homeStatus(){
        if(sleek)return "";
        if(libraryList.getAdapter().getItemCount()==0)return "";
        return homeSection==HomeSection.ARTISTS?"Open an artist to browse songs and releases.":"Hold OK on a song for actions";
    }
    private void updateHome(){
        boolean local=homeSection==HomeSection.FAVOURITES;
        List<NativeTrack> songs=local?favouriteRows.tracks:library;
        featured=playing!=null?playing:songs.isEmpty()?null:songs.get(0);
        heroArt.load(featured==null?"":featured.thumbnailUrl);
        textChanged(heroTitle,featured==null?"Find your next listen":featured.title);
        if(sleek){
            textChanged(heroKicker,featured==null?"Discover":featured==playing?"Now playing":"From your library");
            NativeUi.size(heroTitle,largeType?(heroTitle.length()>14?32:48):18);
            String artist=featured==null?"Search for a song, artist or album.":featured.artist;
            String album=featured==null||featured.album.isEmpty()?"":(artist.isEmpty()?"":"   •   ")+featured.album;
            if(!(artist+album).contentEquals(heroArtist.getText())){
                android.text.SpannableString credit=new android.text.SpannableString(artist+album);
                if(!album.isEmpty())credit.setSpan(new android.text.style.ForegroundColorSpan(theme.muted),
                        artist.length(),credit.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                heroArtist.setText(credit);
            }
            textChanged(heroPlay,featured==null?"Search":featured==playing?"Open player":"Play now");
            heroActions.setContentDescription(featured==null?"Sign in":"Track actions");
        }else{
            textChanged(heroArtist,featured==null?"Search for a song, artist or album.":featured.artist+
                    (featured.album.isEmpty()?"":" · "+featured.album));
            textChanged(heroPlay,featured==null?"Search":featured==playing&&controller!=null&&controller.isPlaying()?"Now playing":"Play now");
            textChanged(heroActions,featured==null?"Sign in":"Track actions");
        }
        textChanged(libraryHint,homeSection==HomeSection.ARTISTS?"Choose Follow on an artist page to save that artist on this TV."
                :local?"Select the heart in Now Playing to save songs on this TV.":libraryMessage);
        libraryHint.setVisibility(libraryList.getAdapter().getItemCount()==0?View.VISIBLE:View.GONE);
    }
    private View createSearch(){
        LinearLayout page=vertical();
        searchHint=subtitle("");pageHeader(page,"Search",searchHint);
        LinearLayout field=row();
        search=new EditText(this);search.setId(View.generateViewId());search.setSingleLine(true);NativeUi.size(search,14);search.setTextColor(theme.ink);
        search.setHintTextColor(theme.muted);search.setHint("Search songs, videos, artists, albums…");
        search.setInputType(InputType.TYPE_CLASS_TEXT);search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(dp(12),0,dp(12),0);NativeUi.icon(search,R.drawable.ic_search,16,10);
        NativeUi.focusable(search,theme.panel,theme.panel,8,theme.border);
        search.setOnEditorActionListener((view,action,event)->{
            if(event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)runSearch();
                return true;
            }
            if(action==EditorInfo.IME_ACTION_SEARCH){runSearch();return true;}
            return false;
        });
        firstFocus.put(Screen.SEARCH,search);
        field.addView(search,flex(38));add(field,"Search",this::runSearch);
        voiceButton=add(field,"Voice",this::startVoiceSearch);NativeUi.icon(voiceButton,R.drawable.ic_voice,15,8);
        page.addView(field,box(-1,40));
        LinearLayout filters=row();
        songsFilter=add(filters,"Songs",()->selectSearchKind(SearchKind.SONGS,true));
        videosFilter=add(filters,"Videos",()->selectSearchKind(SearchKind.VIDEOS,true));
        artistsFilter=add(filters,"Artists",()->selectSearchKind(SearchKind.ARTISTS,true));
        albumsFilter=add(filters,"Albums",()->selectSearchKind(SearchKind.ALBUMS,true));
        for(Button b:new Button[]{songsFilter,videosFilter,artistsFilter,albumsFilter}){
            b.setNextFocusUpId(search.getId());
            NativeUi.focusable(b,0,theme.tint,NativeUi.PILL_RADIUS,theme.border);b.getLayoutParams().height=dp(30);
        }
        page.addView(filters,box(-1,60));styleSearchFilters();
        resultList=recycler(searchRows);page.addView(resultList,flexVertical());return page;
    }
    private final Runnable preloadFocusedSong=()->{
        if(!showingSongResults())return;
        View row=resultList.getFocusedChild();
        int position=row==null?RecyclerView.NO_POSITION:resultList.getChildAdapterPosition(row);
        if(position>=0&&position<results.size())publishPreloads(results.get(position));
    };
    private boolean showingSongResults(){
        return resumed&&screen==Screen.SEARCH&&searchKind.tracks();
    }
    private void publishPreloads(NativeTrack focused){
        var engine=NativePlaybackService.foregroundPlayer();
        if(engine!=null)engine.setBrowsePreloads(resumed,showingSongResults()?results:Collections.emptyList(),focused);
    }
    private void refreshPreloads(){
        main.removeCallbacks(preloadFocusedSong);
        publishPreloads(null);
        if(showingSongResults()&&resultList.hasFocus())main.postDelayed(preloadFocusedSong,400);
    }
    private void searchFocusChanged(View view,boolean focused){
        main.removeCallbacks(preloadFocusedSong);
        if(!showingSongResults())return;
        if(focused)main.postDelayed(preloadFocusedSong,400);
        else publishPreloads(null);
    }
    private View createArtist(){
        LinearLayout page=vertical(),heading=row();
        artistArt=cover(heading,64,160);
        artistTitle=title("Artist");artistSubtitle=subtitle("");labels(heading,artistTitle,artistSubtitle);
        followArtist=add(heading,"Follow",this::toggleArtistFollow);
        add(heading,"Back",this::onBackPressed);add(heading,"Refresh",()->loadArtist(true));
        page.addView(heading,box(-1,66));
        LinearLayout tabs=row();
        artistSongsTab=chip(tabs,"Songs",()->selectArtistTab(true,true));
        artistReleasesTab=chip(tabs,"Releases",()->selectArtistTab(false,true));
        playArtist=primaryAction(tabs,getString(R.string.play_all),this::playArtistSongs);
        ((LinearLayout.LayoutParams)playArtist.getLayoutParams()).setMarginStart(dp(26));
        playArtist.setEnabled(false);artistSongsTab.setEnabled(false);artistReleasesTab.setSelected(true);
        page.addView(tabs,box(-1,46));
        artistList=recycler(artistAlbumRows);
        artistList.addOnScrollListener(new RecyclerView.OnScrollListener(){
            @Override public void onScrolled(RecyclerView list,int dx,int dy){
                if(dy>0)scheduleArtistSongs();
            }
        });
        // Short previews and Back to the same rows can lay out without a scroll event.
        artistList.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->scheduleArtistSongs());
        page.addView(artistList,flexVertical());return page;
    }
    private boolean nearArtistEnd(){
        if(!resumed||screen!=Screen.ARTIST||!showingArtistSongs||!artistLoaded||loadingArtistPlay
                ||artistSongRows.loadingMore||artistSongRows.requiresManualLoad)return false;
        NativeSongPage page=artistSongRows.page;
        if(page==null||!page.hasMore())return false;
        int last=((LinearLayoutManager)artistList.getLayoutManager()).findLastVisibleItemPosition();
        return last!=RecyclerView.NO_POSITION&&page.tracks.size()-1-last<=ARTIST_SONG_LOOKAHEAD;
    }
    private final Runnable loadNextArtistSongs=()->{
        if(nearArtistEnd())artistSongRows.more();
    };
    private void scheduleArtistSongs(){
        if(!nearArtistEnd())return;
        // Buffered rows arrive synchronously. Append outside RecyclerView's layout/scroll pass.
        main.removeCallbacks(loadNextArtistSongs);
        main.post(loadNextArtistSongs);
    }
    private void selectArtistTab(boolean songs,boolean focus){
        cancelArtistPlay();
        boolean available=artistSongRows.getItemCount()>0;
        playArtist.setEnabled(artistLoaded&&available);
        showingArtistSongs=songs&&available;
        artistSongsTab.setEnabled(available);
        artistSongsTab.setSelected(showingArtistSongs);
        artistReleasesTab.setSelected(!showingArtistSongs);
        RecyclerView.Adapter<?> rows=showingArtistSongs?artistSongRows:artistAlbumRows;
        if(artistList.getAdapter()!=rows){
            artistSongRows.stopPaging();
            artistList.setAdapter(rows);
        }
        if(focus){
            status.setText(artistStatus());
            if(rows.getItemCount()>0)focusRow(artistList,0,true,0);
        }
    }
    private void setArtistPlayLoading(boolean loading){
        loadingArtistPlay=loading;
        playArtist.setText(loading?R.string.loading:R.string.play_all);
    }
    private void cancelArtistPlay(){
        if(!loadingArtistPlay)return;
        provider.cancelPending();
        setArtistPlayLoading(false);
        status.setText(artistStatus());
    }
    private void playArtistSongs(){
        if(loadingArtistPlay||!artistLoaded||artistSongRows.page==null)return;
        if(controller==null){status.setText(R.string.player_connecting);return;}
        artistSongRows.stopPaging();
        setArtistPlayLoading(true);
        status.setText(getString(R.string.loading_artist_songs,selectedArtist.title));
        provider.allArtistSongs(artistSongRows.page,NativePlaybackCommands.QUEUE_LIMIT,new NativeMusicProvider.Callback<List<NativeTrack>>(){
            public void onSuccess(List<NativeTrack> songs){
                setArtistPlayLoading(false);
                if(destroyed||isFinishing()||!foreground||screen!=Screen.ARTIST)return;
                String message=songs.size()==NativePlaybackCommands.QUEUE_LIMIT
                        ?getString(R.string.playing_queue_limit,songs.size()):getString(R.string.playing_artist,selectedArtist.title);
                send(NativePlaybackCommands.PLAY_COLLECTION,NativePlaybackCommands.collectionArgs(songs),message);
                show(Screen.NOW,true);
            }
            public void onError(String message){
                setArtistPlayLoading(false);status.setText(message);
            }
        });
    }
    private String artistStatus(){
        if(showingArtistSongs)return artistSongRows.songCount();
        if(artistAlbums.isEmpty())return "No releases found for this artist.";
        return artistComplete?artistAlbums.size()+" releases":"Showing a selection of this artist’s releases.";
    }
    private void updateArtistPage(){
        artistTitle.setText(selectedArtist.title);artistSubtitle.setText(selectedArtist.subtitle);
        artistArt.load(selectedArtist.thumbnailUrl);
        followArtist.setEnabled(TvFollowedArtists.supported(selectedArtist));
        followArtist.setText(follows.contains(selectedArtist)?"Unfollow":"Follow");
    }
    private void toggleArtistFollow(){
        boolean following=follows.contains(selectedArtist);
        if(following)follows.unfollow(selectedArtist);
        else if(!follows.follow(selectedArtist)){
            status.setText(getString(R.string.followed_artist_limit,TvFollowedArtists.LIMIT));
            return;
        }
        followArtist.setText(following?"Follow":"Unfollow");
        status.setText(following?"Removed from Followed artists":"Saved to Home → Followed artists on this TV");
        if(followedRows==null)return;
        // The artist page may have a newer display name than the saved card.
        List<NativeCollection> items=followedRows.items;
        for(int i=0;i<items.size();i++){
            if(!items.get(i).id.equals(selectedArtist.id))continue;
            items.remove(i);
            followedRows.notifyItemRemoved(i);
            break;
        }
        if(!following){
            int insertionPoint=-1-Collections.binarySearch(items,selectedArtist,TvFollowedArtists.ORDER);
            items.add(insertionPoint,selectedArtist);
            followedRows.notifyItemInserted(insertionPoint);
        }
    }
    private View createAlbum(){
        LinearLayout page=vertical(),heading=row();
        albumArt=cover(heading,76,192);
        albumTitle=title("Album");albumSubtitle=subtitle("");labels(heading,albumTitle,albumSubtitle);
        playAlbum=primaryAction(heading,getString(R.string.play_all),()->queueAlbum(NativePlaybackCommands.PLAY_COLLECTION));
        nextAlbum=add(heading,"Play next",()->queueAlbum(NativePlaybackCommands.PLAY_NEXT_COLLECTION));
        addAlbum=add(heading,"Add all to queue",()->queueAlbum(NativePlaybackCommands.ADD_COLLECTION));
        page.addView(heading,box(-1,76));
        LinearLayout details=row();albumNotice=subtitle("");details.addView(albumNotice,flex(40));
        add(details,"Back",this::onBackPressed);add(details,"Refresh",this::loadAlbum);
        page.addView(details,box(-1,44));
        albumList=recycler(albumRows);page.addView(albumList,flexVertical());updateAlbumPage();return page;
    }
    private View createNow(){
        nowHeader=row();
        if(!sleek)nowHeader.addView(title("Now Playing"),flex(-1));
        lyricsButton=add(nowHeader,"Lyrics",this::toggleLyrics);
        modeButton=add(nowHeader,"Video",()->send(NativePlaybackCommands.SET_VIDEO,NativePlaybackCommands.boolArgs(!videoMode),""));
        LinearLayout videoTools=sleek?row():nowHeader;
        if(sleek)videoTools.setGravity(Gravity.CENTER);
        fullScreenButton=add(videoTools,"Full screen",this::enterFullscreen);
        qualityButton=add(videoTools,"Quality",this::showVideoQuality);
        if(!sleek)add(nowHeader,"Queue",()->show(Screen.QUEUE,true));
        Button more=sleek?add(nowHeader,"More",this::playbackOptions)
                :squareAction(nowHeader,"•••",this::playbackOptions);
        more.setContentDescription("More playback options");
        if(sleek){
            SleekUi.utility(lyricsButton,R.drawable.ic_sleek_lyrics);
            SleekUi.utility(modeButton,R.drawable.ic_sleek_video);
            SleekUi.utility(more,R.drawable.ic_sleek_more);
        }
        artFrame=new FrameLayout(this);artFrame.setBackground(NativeUi.shape(this,theme.panel,12,theme.line));
        artwork=new NativeArtworkView(this,covers,640,12);
        artFrame.addView(artwork,new FrameLayout.LayoutParams(-1,-1));
        video=new SurfaceView(this);video.setVisibility(View.GONE);artFrame.addView(video,new FrameLayout.LayoutParams(-1,-1));
        artFrame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,ob)->fitVideoFrame());
        mediaStage=new FrameLayout(this);
        int initial=sleek?-1:dp(200);
        mediaStage.addView(artFrame,new FrameLayout.LayoutParams(initial,initial,Gravity.CENTER));
        if(!sleek)mediaStage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,ob)->sizeMediaFrame());
        playbackState=NativeUi.line(this,"",12,theme.accent);playbackState.setLetterSpacing(.08f);playbackState.setAllCaps(true);
        if(!sleek)NativeUi.icon(playbackState,R.drawable.ic_equalizer,16,7);
        nowTitle=NativeUi.text(this,"",largeType?44:34,theme.ink);
        NativeUi.display(nowTitle,670);nowTitle.setMaxLines(2);
        artistLink=new NowPlayingLink(this,covers,true,()->openPlayingLink(NativeCollection.Kind.ARTIST));
        albumLink=new NowPlayingLink(this,covers,false,()->openPlayingLink(NativeCollection.Kind.ALBUM));
        View.OnFocusChangeListener cancelOnMove=(view,focused)->{if(!focused)cancelPlayingLink();};
        artistLink.setOnFocusChangeListener(cancelOnMove);albumLink.setOnFocusChangeListener(cancelOnMove);
        LinearLayout controls=nowControls=row();controls.setGravity(Gravity.CENTER);
        heart=transport(controls,"Add to favourites",R.drawable.ic_heart,NativeUi.ICON_SIZE,this::toggleFavourite);
        heart.setOnLongClickListener(v->{favouriteOptions();return true;});
        updateHeart();
        skip(controls,-10);
        transport(controls,"Previous",R.drawable.ic_previous,NativeUi.ICON_SIZE,this::previous);
        play=transport(controls,"Play",R.drawable.ic_play,44,this::togglePlay);
        firstFocus.put(Screen.NOW,play);
        transport(controls,"Next",R.drawable.ic_next,NativeUi.ICON_SIZE,this::next);
        skip(controls,10);
        nowRepeat=transport(controls,"Repeat off",R.drawable.ic_repeat,NativeUi.ICON_SIZE,this::cycleRepeat);
        time=NativeUi.line(this,"0:00",11,theme.ink);endTime=NativeUi.line(this,"—",11,theme.ink);
        endTime.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        seek=new SeekBar(this);seekTrack=styleSeek(seek);
        lyrics=new NativeLyricsPanel(this,new NativeLyricsPanel.Clock(){
            public long position(){return controller==null?0:controller.getCurrentPosition();}
            public long duration(){return durationMs();}
            public boolean playing(){return controller!=null&&controller.isPlaying();}
            public void seek(long position){if(controller!=null){controller.seekTo(position);updateTransport();lyrics.updateClock();}}
        });
        createFullscreenOverlay();
        if(sleek){
            sleekPlayer=new SleekPlayer(this,mediaStage,lyrics,controls,nowHeader,videoTools,playbackState,
                    nowTitle,artistLink,albumLink,seek,time,endTime,play,lyricsButton);
            return sleekPlayer;
        }
        LinearLayout page=vertical(),room=row();room.setGravity(Gravity.CENTER_HORIZONTAL);
        page.addView(nowHeader,box(-1,44));
        room.addView(mediaStage,flex(-1));
        nowIdentity=vertical();nowIdentity.setGravity(Gravity.CENTER_VERTICAL);
        nowIdentity.addView(playbackState,box(-1,22));
        nowIdentity.addView(nowTitle,box(-1,-2));
        LinearLayout.LayoutParams artistBounds=box(-1,64);artistBounds.topMargin=dp(16);
        LinearLayout.LayoutParams albumBounds=box(-1,64);albumBounds.topMargin=dp(8);
        nowIdentity.addView(artistLink,artistBounds);nowIdentity.addView(albumLink,albumBounds);
        LinearLayout.LayoutParams controlBounds=box(-1,56);controlBounds.topMargin=dp(14);
        nowIdentity.addView(controls,controlBounds);
        LinearLayout progress=row();
        progress.addView(time,box(-2,36));
        progress.addView(seek,flex(36));progress.addView(endTime,box(-2,36));nowIdentity.addView(progress,box(-1,36));
        for(int i=0;i<controls.getChildCount();i++){
            View button=controls.getChildAt(i);
            button.setNextFocusDownId(seek.getId());
        }
        seek.setNextFocusUpId(play.getId());
        LinearLayout.LayoutParams details=flex(-1);details.setMarginStart(dp(36));
        room.addView(nowIdentity,details);
        mediaStage.addView(lyrics,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        page.addView(room,flexVertical());
        return page;
    }
    private void tintPages(int accent){
        coverControls.update(accent);
        seekTrack.setAccent(accent);
        fullscreenTrack.setAccent(accent);
        lyrics.setAccent(accent);
        ColorStateList tint=coverControls.highlight;
        playbackState.setTextColor(tint);
        playbackState.setCompoundDrawableTintList(tint);
        // Quiet uses stateful icon colors so a focused heart or repeat glyph stays visible.
        if(quietButtons!=null)return;
        if(nowRepeat.isSelected())nowRepeat.setCompoundDrawableTintList(tint);
        heart.setCompoundDrawableTintList(new ColorStateList(new int[][]{{android.R.attr.state_selected},{}},
                new int[]{accent,theme.ink}));
    }
    private WaveTrack styleSeek(SeekBar bar){
        bar.setId(View.generateViewId());bar.setContentDescription("Seek by 10 seconds");
        WaveTrack track=new WaveTrack(bar);
        NativeUi.focusable(bar,0,theme.tint,8,0);
        bar.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_DPAD_LEFT&&key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN)seekRelative(key==KeyEvent.KEYCODE_DPAD_LEFT?-10_000:10_000);
            return true;
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){
                if(bar==fullscreenSeek){fullscreenSeeking=true;main.removeCallbacks(hideFullscreenControlsTask);}
                else seeking=true;
                scheduleClock();
            }
            public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                if(!fromUser)return;
                long duration=durationMs();
                if(duration<=0)return;
                long at=duration*value/bar.getMax();
                track.setPosition(at);
                if(bar==fullscreenSeek)textChanged(fullscreenTime,NativeUi.time(at)+" / "+NativeUi.time(duration));
                else textChanged(time,NativeUi.time(at));
            }
            public void onStopTrackingTouch(SeekBar bar){
                if(bar==fullscreenSeek)fullscreenSeeking=false;
                else seeking=false;
                long duration=durationMs();
                if(duration>0&&foreground&&fullscreen==(bar==fullscreenSeek))controller.seekTo(duration*bar.getProgress()/bar.getMax());
                updateTransport();scheduleClock();
                if(bar==fullscreenSeek)armFullscreenHide();
            }
        });
        return track;
    }
    private void skip(LinearLayout row,int seconds){
        Button b=add(row,seconds<0?"−10":"+10",()->seekRelative(seconds*1000L));
        b.setContentDescription(seconds<0?"Rewind 10 seconds":"Forward 10 seconds");
        b.getLayoutParams().width=b.getLayoutParams().height=dp(NativeUi.ICON_SIZE);
        NativeUi.iconButton(b,false);
    }
    private void cycleRepeat(){
        send(NativePlaybackCommands.SET_REPEAT,NativePlaybackCommands.repeatArgs((repeat+1)%3),"");
    }
    private void updateRepeat(){
        boolean one=repeat==Player.REPEAT_MODE_ONE;
        String label=one?"Repeat one":repeat==Player.REPEAT_MODE_ALL?"Repeat all":"Repeat off";
        textChanged(repeatButton,label);
        if(label.contentEquals(nowRepeat.getContentDescription()))return;
        nowRepeat.setContentDescription(label);
        nowRepeat.setSelected(repeat!=Player.REPEAT_MODE_OFF);
        NativeUi.replaceIcon(nowRepeat,one?R.drawable.ic_repeat_one:R.drawable.ic_repeat);
        if(quietButtons!=null)return;
        int accent=coverBackdrop==null?theme.accent:coverBackdrop.accent();
        nowRepeat.setCompoundDrawableTintList(ColorStateList.valueOf(nowRepeat.isSelected()?accent:theme.ink));
    }
    private View createQueue(){
        LinearLayout page=vertical();
        queueHint=subtitle("Current and upcoming tracks");
        LinearLayout tools=pageHeader(page,"Queue",queueHint);
        shuffleButton=chip(tools,"Shuffle off",()->send(NativePlaybackCommands.SET_SHUFFLE,NativePlaybackCommands.boolArgs(!shuffle),""));
        repeatButton=chip(tools,"Repeat off",this::cycleRepeat);
        reverseButton=add(tools,getString(R.string.reverse),()->send(NativePlaybackCommands.REVERSE_UPCOMING,
                Bundle.EMPTY,getString(R.string.upcoming_reversed)));
        NativeUi.icon(reverseButton,R.drawable.ic_reverse,15,5);
        reverseButton.setCompoundDrawableTintList(reverseButton.getTextColors());
        reverseButton.setContentDescription(getString(R.string.reverse_upcoming));
        reverseButton.setEnabled(false);
        add(tools,"Clear",this::clearUpcoming);
        undoButton=add(tools,"Undo",()->send(NativePlaybackCommands.UNDO,Bundle.EMPTY,"Removal undone."));
        undoButton.setEnabled(false);
        add(tools,"Save queue",this::saveQueue);
        queueList=recycler(queueRows);page.addView(queueList,flexVertical());return page;
    }
    /** Browse one list at a time. History retains IDs, never old copies of editable playlists. */
    private final class PlaylistPage extends RecyclerView.Adapter<TrackHolder> {
        final LinearLayout page=vertical(),heading=row(),tools=row();
        final TextView name=title("Playlists"),detail=subtitle(getString(R.string.playlist_saved_here));
        final TextView hint=subtitle("");
        final Button create,spotifyButton,backButton,rename,delete,refresh,playAll,next,append,find;
        final SpotifyPanel spotify;
        List<Summary> index=Collections.emptyList();
        final RecyclerView list=recycler(this);
        Playlist current;
        String id="";

        PlaylistPage(){
            labels(heading,name,detail);
            create=primaryAction(heading,"New playlist",()->playlistEditor.name(null,Collections.emptyList(),this::open));
            spotify=new SpotifyPanel(NativeTvActivity.this,playlistEditor,this::open);
            spotifyButton=add(heading,"Spotify",spotify::open);
            backButton=add(heading,"Back",NativeTvActivity.this::onBackPressed);
            refresh=add(heading,"Refresh",this::reload);
            rename=add(heading,"Rename",()->playlistEditor.name(current,current.tracks,this::updateHeader));
            delete=add(heading,"Delete",this::confirmDelete);
            page.addView(heading,box(-1,52));
            playAll=primaryAction(tools,getString(R.string.play_all),()->queue(NativePlaybackCommands.PLAY_COLLECTION));
            next=add(tools,"Play next",()->queue(NativePlaybackCommands.PLAY_NEXT_COLLECTION));
            append=add(tools,"Add all to queue",()->queue(NativePlaybackCommands.ADD_COLLECTION));
            find=add(tools,"Find music",NativeTvActivity.this::findMusic);
            NativeUi.icon(find,R.drawable.ic_search,15,8);
            page.addView(tools,box(-1,50));
            page.addView(hint,box(-1,34));
            page.addView(list,flexVertical());
        }

        void clearRows(){
            int previous=getItemCount();
            index=Collections.emptyList();
            current=null;
            if(previous>0)notifyItemRangeRemoved(0,previous);
        }
        void reload(){enter(captureNavigation());}
        void enter(NavigationState state){
            playlistEditor.leave();
            id=state==null?"":state.playlistId;
            clearRows();
            boolean shelf=id.isEmpty();
            name.setText(shelf?"Playlists":"TV playlist");
            detail.setText(R.string.playlist_saved_here);
            hint.setText(shelf?"Loading playlists…":"Opening playlist…");
            create.setVisibility(shelf?View.VISIBLE:View.GONE);
            spotifyButton.setVisibility(shelf?View.VISIBLE:View.GONE);
            backButton.setVisibility(shelf?View.GONE:View.VISIBLE);
            rename.setVisibility(View.GONE);delete.setVisibility(View.GONE);tools.setVisibility(View.GONE);
            focusTarget(shelf?create:refresh);
            if(shelf){
                playlistEditor.lists(items->{
                    index=items;
                    hint.setText(items.isEmpty()?"Choose New playlist or hold OK on a song and select Add to playlist."
                            :"Select a playlist to play or edit it.");
                    if(!items.isEmpty())notifyItemRangeInserted(0,items.size());
                    restore(state);
                },hint::setText);
            }else{
                playlistEditor.open(id,playlist->{bind(playlist);restore(state);},hint::setText);
            }
        }

        void restore(NavigationState state){
            if(!page.hasFocus())return;
            if(state!=null){
                if(state.position>=0&&getItemCount()>0){
                    int position=Math.min(state.position,getItemCount()-1);
                    if(current==null){
                        for(int i=0;i<index.size();i++)if(index.get(i).id.equals(state.playlistRow))position=i;
                    }
                    restoreRowFocus(list,position,state.action,0);
                    return;
                }
                if(state.focus!=null&&isWithin(page,state.focus)&&state.focus.isShown()&&state.focus.isEnabled()){
                    focusTarget(state.focus);return;
                }
            }
            focusTarget(current==null?create:current.tracks.isEmpty()?find:playAll);
        }

        void open(Summary item){
            rememberNavigation();
            if(item instanceof Playlist){
                id=item.id;
                create.setVisibility(View.GONE);spotifyButton.setVisibility(View.GONE);backButton.setVisibility(View.VISIBLE);
                bind((Playlist)item);
                focusTarget(find);
            }else{
                NavigationState state=new NavigationState();state.playlistId=item.id;
                enter(state);
            }
            list.scrollToPosition(0);
        }

        void bind(Playlist item){
            clearRows();
            updateHeader(item);
            if(!item.tracks.isEmpty())notifyItemRangeInserted(0,item.tracks.size());
        }

        void updateHeader(Playlist item){
            current=item;
            name.setText(item.title);
            detail.setText(getString(R.string.playlist_summary,PlaylistEditor.count(item.count)));
            rename.setVisibility(View.VISIBLE);delete.setVisibility(View.VISIBLE);tools.setVisibility(View.VISIBLE);
            boolean empty=item.tracks.isEmpty();
            playAll.setEnabled(!empty);next.setEnabled(!empty);append.setEnabled(!empty);
            hint.setText(empty?"Find music, hold OK on a song and choose Add to playlist."
                    :"Play all replaces the queue. Hold OK on a song to move or remove it.");
        }

        void confirmDelete(){
            playlistEditor.confirmDelete(current,()->{
                back.removeIf(state->state.screen==Screen.PLAYLISTS&&id.equals(state.playlistId));
                if(!back.isEmpty())restoreNavigation(back.removeLast());
                else enter(null);
                forward.clear();
            });
        }

        void queue(String action){
            if(controller==null){status.setText(R.string.player_connecting);return;}
            try{
                Bundle args=NativePlaybackCommands.collectionArgs(current.tracks);
                boolean play=action.equals(NativePlaybackCommands.PLAY_COLLECTION);
                send(action,args,play?"Playing "+current.title:action.equals(NativePlaybackCommands.PLAY_NEXT_COLLECTION)
                        ?"Playlist will play next.":"Playlist added to your queue.");
                if(play)show(Screen.NOW,true);
            }catch(IllegalArgumentException invalid){status.setText(invalid.getMessage());}
        }

        private void options(TrackHolder holder){
            int position=holder.getBindingAdapterPosition();
            Playlist item=current;
            if(position==RecyclerView.NO_POSITION||item==null)return;
            NativeTrack track=item.tracks.get(position);
            List<String> names=new ArrayList<>();
            names.add("Play next");names.add("Add to queue");names.add("Add to playlist");
            if(position>0)names.add("Move up");
            if(position+1<item.count)names.add("Move down");
            names.add("Remove from playlist");
            dialog(track.title,names.toArray(new String[0]),which->{
                if(which==0){queueTrack(track,NativePlaybackCommands.PLAY_NEXT);return;}
                if(which==1){queueTrack(track,NativePlaybackCommands.ADD_END);return;}
                if(which==2){
                    playlistEditor.choose(Collections.singletonList(track),saved->{
                        if(!saved.id.equals(id))return;
                        bind(saved);
                        if(page.hasFocus())restoreRowFocus(list,Math.min(position,saved.count-1),true,0);
                    });
                    return;
                }
                List<NativeTrack> edited=new ArrayList<>(item.tracks);
                edited.remove(position);
                boolean remove=which==names.size()-1;
                int target=remove?Math.min(position,edited.size()-1):position+(position>0&&which==3?-1:1);
                if(!remove)edited.add(target,track);
                playlistEditor.edit(item,edited,saved->{
                    updateHeader(saved);
                    // The track number is part of the label, so renumber only the affected rows.
                    if(remove){
                        notifyItemRemoved(position);
                        if(position<edited.size())notifyItemRangeChanged(position,edited.size()-position);
                    }else notifyItemRangeChanged(Math.min(position,target),2);
                    if(!page.hasFocus())return;
                    if(target<0)focusTarget(find);
                    else restoreRowFocus(list,target,true,0);
                });
            });
        }

        @Override public int getItemCount(){return current==null?index.size():current.tracks.size();}
        // A playlist's Open label needs a wider button than a track's menu.
        @Override public int getItemViewType(int position){return current==null?0:1;}
        @Override public TrackHolder onCreateViewHolder(ViewGroup parent,int type){
            return new TrackHolder(false,42,type==0?RowAction.OPEN:RowAction.MENU);
        }
        @Override public void onBindViewHolder(TrackHolder holder,int position){
            Playlist item=current;
            if(item==null){
                Summary summary=index.get(position);
                holder.art.setVisibility(View.GONE);
                holder.title.setText(summary.title);NativeUi.icon(holder.title,R.drawable.ic_playlist,14,8);
                holder.detail.setText(PlaylistEditor.count(summary.count));
                holder.actions.setText(R.string.open_playlist);
                holder.actions.setContentDescription(getString(R.string.open_playlist_named,summary.title));
                holder.main.setOnClickListener(v->open(summary));holder.actions.setOnClickListener(v->open(summary));
            }else{
                NativeTrack track=item.tracks.get(position);
                holder.art.setVisibility(View.VISIBLE);holder.art.load(track.thumbnailUrl);
                holder.title.setCompoundDrawables(null,null,null,null);
                holder.title.setText(getString(R.string.playlist_track,position+1,track.title));
                String duration=track.durationSeconds>0?NativeUi.time(track.durationSeconds*1000L):"";
                holder.detail.setText(track.artist.isEmpty()?duration:duration.isEmpty()?track.artist
                        :getString(R.string.artist_and_duration,track.artist,duration));
                holder.main.setOnClickListener(v->queueTrack(track,NativePlaybackCommands.PLAY_NOW));
                holder.actions.setOnClickListener(v->options(holder));
                holder.main.setOnLongClickListener(v->{options(holder);return true;});
            }
        }
    }
    private View createAccount(){
        account=new AccountPage(this,covers,action->{
            switch(action){
                case SIGN_IN: signIn();break;
                case REFRESH: loadLibrary();break;
                case HOME: show(Screen.HOME,true);break;
                case LIBRARY: selectHomeSection(HomeSection.LIKES);show(Screen.HOME,true);focusRow(libraryList,0,true,0);break;
                case SEARCH: findMusic();break;
                case PHONES: connectPhone();break;
                case SETTINGS: show(Screen.PREFERENCES,true);break;
            }
        },track->queueTrack(track,NativePlaybackCommands.PLAY_NOW),this::trackActions);
        firstFocus.put(Screen.ACCOUNT,account.signIn);
        return account.root;
    }
    private TextView option(LinearLayout list,String name,String detail,String value,Runnable callback){
        LinearLayout item=row();item.setPadding(dp(10),0,dp(10),0);
        TextView heading=NativeUi.line(this,name,13,theme.ink);NativeUi.weight(heading,500);
        TextView hint=NativeUi.text(this,detail,11,theme.muted);hint.setMaxLines(2);
        labels(item,heading,hint);
        TextView badge=NativeUi.line(this,value,11,theme.ink);
        if(callback!=null){
            badge.setPadding(dp(12),0,dp(12),0);NativeUi.surface(badge,theme.panel,24,theme.line);
            item.addView(badge,box(-2,28));NativeUi.focusable(item,0,theme.card,6,0);
            item.setOnClickListener(v->callback.run());
        }
        // Preferences share the available height. The non-interactive guide wraps its rows.
        list.addView(item,callback==null?box(-1,57):flexVertical());
        View line=new View(this);line.setBackgroundColor(theme.line);list.addView(line,box(-1,1));
        return badge;
    }
    private void connectPhone(){hideKeyboard();phones.open();}
    private void editAppearance(){
        appearanceDialog=new AppearanceDialog(this,appearance,()->{
            // The session stays in the foreground while the activity rebuilds the retained pages.
            applyingAppearance=true;
            recreate();
        });
        appearanceDialog.setOnDismissListener(dialog->appearanceDialog=null);
        appearanceDialog.show();
    }
    private void setPlaybackLogsEnabled(boolean enabled){
        diagnostics.setEnabled(enabled);
        if(!enabled)phones.revokePlaybackLogs();
        playbackLogsValue.setText(enabled?"On":"Off");
        status.setText(enabled?"Saving playback logs on this TV.":"Playback logs cleared.");
    }
    private View createPreferences(){
        LinearLayout page=vertical();
        add(pageHeader(page,"Preferences",subtitle("Appearance, playback and storage on this TV")),"Connect phone",this::connectPhone);
        TextView style=option(page,"Appearance",(sleek?"Sleek":"Classic")+"  ·  "+theme.name+"  ·  "+face.label+"  ·  "+(largeType?"Large":"Standard")
                +(quietButtons==null?"":"  ·  Quiet buttons"),"Layout, themes, buttons and fonts",this::editAppearance);
        firstFocus.put(Screen.PREFERENCES,(View)style.getParent());
        backgroundValue=option(page,"Background playback","Keep audio playing while browsing other TV apps","Off",
                ()->send(NativePlaybackCommands.SET_BACKGROUND,NativePlaybackCommands.boolArgs(!background),"Listening preference saved."));
        option(page,"Saved queue","Restore your last queue and playback position","Resume",this::restoreQueue);
        option(page,"Retry playback","Try loading the current track again","Retry",this::retryPlayback);
        playbackLogsValue=option(page,"Playback logs",
                "Keep the last 100 events on this TV. Share via Phones → Access. Turning off clears the logs.",
                diagnostics.isEnabled()?"On":"Off",()->setPlaybackLogsEnabled(!diagnostics.isEnabled()));
        option(page,"Artwork cache","Free cached covers without changing your library","Clear cache",()->{
            covers.cache.evictAll();covers.colors.evictAll();status.setText("Artwork cache cleared.");
        });
        option(page,"Remote Guide","Learn the controls and shortcuts","Open",()->show(Screen.GUIDE,true));
        return page;
    }
    private View createGuide(){
        LinearLayout page=vertical();LinearLayout top=pageHeader(page,"Remote Guide",subtitle("Five-way navigation and shortcuts"));
        add(top,"Done",this::onBackPressed);
        LinearLayout body=row(),remote=vertical();remote.setGravity(Gravity.CENTER);
        NativeUi.surface(remote,theme.panel,20,theme.border);
        TextView mic=NativeUi.line(this,"Mic",10,theme.ink);mic.setGravity(Gravity.CENTER);
        NativeUi.surface(mic,theme.panel,14,0);remote.addView(mic,box(26,26));
        FrameLayout pad=new FrameLayout(this);NativeUi.surface(pad,theme.card,36,0);
        View center=new View(this);center.setBackground(NativeUi.shape(this,theme.ink,12,0));
        pad.addView(center,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
        LinearLayout.LayoutParams bounds=box(68,68);bounds.topMargin=bounds.bottomMargin=dp(10);remote.addView(pad,bounds);
        LinearLayout skip=row();
        for(int icon:new int[]{R.drawable.ic_previous,R.drawable.ic_next}){
            TextView key=NativeUi.line(this,"",10,theme.ink);NativeUi.icon(key,icon,16,0);
            key.setPadding(dp(12),0,dp(12),0);NativeUi.surface(key,theme.panel,16,0);
            skip.addView(key,box(40,26));
        }
        remote.addView(skip,box(-2,36));
        TextView ok=NativeUi.line(this,"Play / Pause",10,theme.ink);ok.setGravity(Gravity.CENTER);
        NativeUi.surface(ok,theme.panel,16,0);remote.addView(ok,box(80,26));
        bounds=box(120,220);bounds.setMarginEnd(dp(28));body.addView(remote,bounds);
        LinearLayout guide=vertical();
        option(guide,"Arrows and OK","Move and select. Hold OK on a song or the heart for actions.","",null);
        option(guide,"Menu and Back",sleek?"Open the sidebar with Menu or Library. Back closes lyrics or returns to the previous screen."
                :"Expand or collapse navigation with Menu. Back returns to the previous screen.","",null);
        option(guide,"Search and Info","Search opens the keyboard. Info toggles lyrics. Choose Voice to speak a search.","",null);
        option(guide,"Queue","Choose Move in Actions, use Up or Down, then OK to save or Back to cancel.","",null);
        option(guide,"Playback","Hold OK on other controls to play or pause. Channel +/− skips tracks. Left or Right on the seek bar skips 10 seconds.","",null);
        option(guide,"Full screen","OK shows controls. Back hides them. Press Back again to exit.","",null);
        body.addView(guide,flex(-2));page.addView(body,flexVertical());return page;
    }
    private RecyclerView recycler(RecyclerView.Adapter<?> adapter){
        RecyclerView v=new RecyclerView(this);
        // D-pad repeats can arrive before smooth scrolling finishes. An off-screen
        // focused holder gets recycled and Android sends the next press to the top bar.
        v.setLayoutManager(adapter==searchRows?new LinearLayoutManager(this){
            @Override public boolean requestChildRectangleOnScreen(RecyclerView parent,View child,
                    Rect rect,boolean immediate,boolean focusedChildVisible){
                return super.requestChildRectangleOnScreen(parent,child,rect,true,focusedChildVisible);
            }
        }:new LinearLayoutManager(this));
        v.setAdapter(adapter);
        v.setItemAnimator(null);v.setPadding(0,dp(3),0,dp(8));return v;
    }
    private Button add(LinearLayout row,String label,Runnable action){
        Button b=NativeUi.button(this,label,action);LinearLayout.LayoutParams p=box(-2,quietButtons!=null?36:NativeUi.ACTION_HEIGHT);
        if(row.getChildCount()>0)p.setMarginStart(dp(10));
        row.addView(b,p);return b;
    }
    private LinearLayout.LayoutParams iconBox(){return box(NativeUi.ICON_SIZE,NativeUi.ICON_SIZE);}
    private Button squareAction(LinearLayout row,String label,Runnable action){
        Button b=add(row,label,action);
        b.getLayoutParams().width=b.getLayoutParams().height=dp(NativeUi.ICON_SIZE);
        NativeUi.iconButton(b,true);return b;
    }
    private Button primaryAction(LinearLayout row,String label,Runnable action){
        Button b=add(row,label,action);NativeUi.primary(b);return b;
    }
    private Button chip(LinearLayout row,String label,Runnable action){
        Button b=add(row,label,action);NativeUi.chip(b);if(quietButtons==null)b.getLayoutParams().height=dp(28);return b;
    }
    private Button transport(LinearLayout row,String label,int icon,int width,Runnable action){
        Button b=add(row,label,action);NativeUi.glyph(b,icon,label,width,icon==R.drawable.ic_play);
        b.getLayoutParams().width=b.getLayoutParams().height=dp(width);return b;
    }
    private void show(Screen destination,boolean record){
        if(fullscreen&&destination==Screen.NOW){updateNow();updateTransport();return;}
        if(destination!=Screen.NOW)dismissQualityDialog();
        if(fullscreen&&destination!=Screen.NOW)exitFullscreen(false);
        if(destination!=Screen.SEARCH&&(voiceInFlight||voiceResumeReady||voiceDialog!=null))cancelNativeVoice(false,false);
        View focused=getCurrentFocus();if(focused!=null)retainedFocus.put(screen,focused);
        hideKeyboard();
        if(record&&destination!=screen)rememberNavigation();
        if(screen!=destination){
            playlistEditor.leave();
            if(screen==Screen.ARTIST){playingArtist.leavePage();cancelArtistPlay();artistSongRows.stopPaging();}
            if(screen==Screen.SEARCH)searchRows.stopPaging();
        }
        if(screen==Screen.NOW&&destination!=Screen.NOW){cancelPlayingLink();cancelArtworkRepair();lyrics.stop();artwork.stopLoading();detachVideo();}
        if(!moving.isEmpty()&&destination!=Screen.QUEUE)cancelMove();
        screen=destination;updateVideoVisibility();
        if(sleek)updateMast();
        else mini.setVisibility(destination==Screen.NOW?View.GONE:View.VISIBLE);
        status.setVisibility(View.VISIBLE);
        for(Screen key:destinations.keySet())destinations.get(key).setSelected(key==destination);
        accountButton.setSelected(destination==Screen.ACCOUNT);
        status.setText(!lastError.isEmpty()?lastError:destination==Screen.HOME?homeStatus():"");
        if(destination==Screen.HOME)updateHome();
        if(destination==Screen.FAVOURITES)prepareFavourites();
        content.removeAllViews();
        View page=pages.get(destination);
        content.addView(page,new FrameLayout.LayoutParams(-1,-1));
        refreshPreloads();
        if(destination==Screen.NOW)updateNow();
        else if(destination!=Screen.ARTIST&&(controller==null||!controller.isPlaying()))playingArtist.stop();
        if(coverBackdrop!=null)themeCover().reportColor();
        if(destination==Screen.QUEUE)requestSnapshot();
        if(libraryNeedsRefresh&&(destination==Screen.HOME||destination==Screen.ACCOUNT))loadLibrary();
        else if(destination==Screen.ACCOUNT)updateAccount();
        if(!restoringNavigation&&destination==Screen.PLAYLISTS)playlists.enter(null);
        else if(!restoringNavigation)page.post(()->{
            if(screen!=destination||destroyed)return;
            View restore=retainedFocus.get(destination);
            if(restore!=null&&restore.isShown()&&isWithin(page,restore))focusTarget(restore);
            else if(destination==Screen.FAVOURITES&&favouriteRows.getItemCount()>0)focusRow(favouritesList,0,true,0);
            else if(firstFocus.containsKey(destination))focusTarget(firstFocus.get(destination));
            else page.requestFocus(View.FOCUS_DOWN);
        });
        updateTransport();scheduleClock();
    }
    private void updateMast(){
        boolean immersive=screen==Screen.HOME||screen==Screen.NOW;
        mast.setVisibility(fullscreen?View.GONE:View.VISIBLE);
        mast.getLayoutParams().height=dp(immersive?86:68);
        header.getLayoutParams().height=dp(immersive?86:46);
        heroArt.setVisibility(screen==Screen.HOME?View.VISIBLE:View.GONE);
        mastHome.setSelected(screen==Screen.HOME);
        mastSearch.setSelected(screen==Screen.SEARCH);
        mastQueue.setSelected(screen==Screen.QUEUE);
        mastLibrary.setSelected(!immersive&&screen!=Screen.SEARCH&&screen!=Screen.QUEUE&&screen!=Screen.ACCOUNT);
        mini.setVisibility(immersive?View.GONE:View.VISIBLE);
        int inset=immersive?0:dp(52);
        content.setPadding(inset,0,inset,0);
        mast.requestLayout();
    }
    private boolean isWithin(View page,View view){
        while(view.getParent() instanceof View){
            if(view.getParent()==page)return true;
            view=(View)view.getParent();
        }
        return false;
    }
    private Button selectedSearchFilter(){
        switch(searchKind){
            case VIDEOS:return videosFilter;
            case ARTISTS:return artistsFilter;
            case ALBUMS:return albumsFilter;
            default:return songsFilter;
        }
    }
    private void bindSearchFocus(TrackHolder holder,int position){
        int up=position==0?selectedSearchFilter().getId():View.NO_ID;
        holder.main.setNextFocusUpId(up);
        holder.actions.setNextFocusUpId(up);
    }
    private void styleSearchFilters(){
        search.setNextFocusDownId(selectedSearchFilter().getId());
        songsFilter.setSelected(searchKind==SearchKind.SONGS);
        videosFilter.setSelected(searchKind==SearchKind.VIDEOS);
        artistsFilter.setSelected(searchKind==SearchKind.ARTISTS);
        albumsFilter.setSelected(searchKind==SearchKind.ALBUMS);
        searchHint.setText(searchKind==SearchKind.SONGS?"Play a song or open ••• for queue options."
                :searchKind==SearchKind.VIDEOS?"Play the selected video recording or open ••• for queue options."
                :searchKind==SearchKind.ARTISTS?"Open an artist to browse songs and releases.":"Open an album to see its tracks and queue it together.");
    }
    private void selectSearchKind(SearchKind kind,boolean performSearch){
        if(searchKind==kind){if(performSearch&&!search.getText().toString().trim().isEmpty())runSearch();return;}
        searchKind=kind;searchLoaded=false;searchGeneration++;
        searchRows.setPage(null);
        if(kind.tracks()){resultList.setAdapter(searchRows);}
        else{searchCollections.clear();collectionSearchRows.notifyDataSetChanged();resultList.setAdapter(collectionSearchRows);}
        styleSearchFilters();
        if(performSearch&&!search.getText().toString().trim().isEmpty())runSearch();
    }
    private void runSearch(){
        String query=search.getText().toString().trim();if(query.isEmpty()){search.requestFocus();openKeyboard();return;}
        hideKeyboard();long generation=++searchGeneration;searchLoaded=false;status.setVisibility(View.VISIBLE);
        status.setText("Searching "+searchKind.name().toLowerCase(java.util.Locale.ROOT)+" for “"+query+"”…");
        if(searchKind.tracks()){
            searchRows.setPage(null);resultList.setAdapter(searchRows);
            provider.search(query,searchKind.filter(),new NativeMusicProvider.Callback<NativeSongPage>(){
                public void onSuccess(NativeSongPage page){
                    if(destroyed||isFinishing()||generation!=searchGeneration)return;
                    searchRows.setPage(page);searchLoaded=true;
                    if(screen==Screen.SEARCH)status.setText(results.isEmpty()?"No matches. Try another search.":searchRows.songCount());
                    if(screen==Screen.SEARCH&&!results.isEmpty())focusRow(resultList,0,true,0);
                }
                public void onError(String message){if(generation==searchGeneration){searchLoaded=true;status.setText(message);}}
            });
        }else{
            searchCollections.clear();collectionSearchRows.notifyDataSetChanged();resultList.setAdapter(collectionSearchRows);
            NativeMusicProvider.Callback<List<NativeCollection>> callback=new NativeMusicProvider.Callback<List<NativeCollection>>(){
                public void onSuccess(List<NativeCollection> items){
                    if(destroyed||isFinishing()||generation!=searchGeneration)return;
                    searchCollections.clear();searchCollections.addAll(items);searchLoaded=true;collectionSearchRows.notifyDataSetChanged();
                    status.setText(items.isEmpty()?"No matches. Try an artist name or album title.":items.size()+" results · OK opens");
                    if(screen==Screen.SEARCH&&!items.isEmpty())focusRow(resultList,0,true,0);
                }
                public void onError(String message){if(generation==searchGeneration){searchLoaded=true;status.setText(message);}}
            };
            if(searchKind==SearchKind.ARTISTS)provider.searchArtists(query,callback);else provider.searchAlbums(query,callback);
        }
    }
    private void navigateSearch(String query,SearchKind kind){
        rememberNavigation();selectSearchKind(kind,false);search.setText(query);show(Screen.SEARCH,false);runSearch();
    }
    private NativeCollection playingTarget(NativeCollection.Kind kind){
        NativeCollection previous=kind==NativeCollection.Kind.ARTIST?selectedArtist:selectedAlbum;
        NativeCollection target=NowPlayingLink.target(playing,kind,previous);
        if(target==null&&playing!=null){
            if(resolvedLinks!=null&&playing.videoId.equals(resolvedLinks.videoId))
                target=NowPlayingLink.target(resolvedLinks,kind,previous);
            if(target==null&&kind==NativeCollection.Kind.ARTIST)
                target=NowPlayingLink.target(playingArtist.linksFor(playing),kind,previous);
        }
        return kind==NativeCollection.Kind.ARTIST?playingArtist.portraitFor(target):target;
    }
    private void cancelPlayingLink(){
        if(pendingLinkEntry.isEmpty())return;
        pendingLinkEntry="";
        playingArtist.leaveLink();
        provider.cancelPending();
        status.setText(lastError);
    }
    private void openPlayingLink(NativeCollection.Kind kind){
        if(playing==null||screen!=Screen.NOW||fullscreen)return;
        cancelPlayingLink();
        NativeCollection direct=playingTarget(kind);
        if(direct!=null){openCollection(direct);return;}
        cancelArtworkRepair();
        String entry=currentEntryId();
        pendingLinkEntry=entry;
        boolean artist=kind==NativeCollection.Kind.ARTIST;
        String name=artist||playing.album.isEmpty()?playing.artist:playing.album;
        status.setText(artist?"Finding artist…":"Finding album…");
        NativeMusicProvider.Callback<NativeTrack> callback=new NativeMusicProvider.Callback<NativeTrack>(){
            private boolean finish(){
                if(!entry.equals(pendingLinkEntry))return false;
                pendingLinkEntry="";
                status.setText(lastError);
                MediaItem item=controller==null?null:controller.getCurrentMediaItem();
                return !destroyed&&resumed&&screen==Screen.NOW&&!fullscreen&&item!=null
                        &&entry.equals(currentEntryId())&&entry.equals(item.mediaId);
            }
            public void onSuccess(NativeTrack linked){
                if(!finish())return;
                resolvedLinks=linked;
                NativeCollection collection=playingTarget(kind);
                if(collection!=null){openCollection(collection);return;}
                dialog(artist?"No artist page linked":"No album page linked",
                        new String[]{artist?"Search artists":"Search albums"},
                        which->navigateSearch(name,artist?SearchKind.ARTISTS:SearchKind.ALBUMS));
            }
            public void onError(String message){
                if(finish())status.setText(message);
            }
        };
        if(!playingArtist.joinLinks(playing,callback))provider.recordingLinks(playing,callback);
    }
    private void openCollection(NativeCollection collection){
        if(collection==null)return;rememberNavigation();
        if(collection.kind==NativeCollection.Kind.ARTIST){
            selectedArtist=collection;artistAlbums.clear();artistLoaded=false;artistAlbumRows.notifyDataSetChanged();
            artistSongRows.setPage(null);selectArtistTab(false,false);
            updateArtistPage();
            show(Screen.ARTIST,false);loadArtist();
        }else{
            selectedAlbum=collection;albumTracks.clear();albumLoaded=false;albumComplete=true;albumRows.notifyDataSetChanged();
            updateAlbumPage();show(Screen.ALBUM,false);loadAlbum();
        }
    }
    private void loadArtist(){loadArtist(false);}
    private void loadArtist(boolean refresh){
        if(selectedArtist==null)return;
        cancelArtistPlay();playArtist.setEnabled(false);
        final boolean preferSongs=!artistLoaded||showingArtistSongs;
        artistSongRows.stopPaging();
        final String id=selectedArtist.id;long generation=++browseGeneration;artistLoaded=false;status.setText("Loading songs and releases…");
        NativeMusicProvider.Callback<NativeArtistPage> callback=new NativeMusicProvider.Callback<NativeArtistPage>(){
            public void onSuccess(NativeArtistPage page){
                if(destroyed||generation!=browseGeneration||screen!=Screen.ARTIST||selectedArtist==null||!id.equals(selectedArtist.id))return;
                if(page.artist!=null)selectedArtist=page.artist;
                playingArtist.remember(page);
                artistAlbums.clear();artistAlbums.addAll(page.albums);artistLoaded=true;artistComplete=page.complete;
                updateArtistPage();artistAlbumRows.notifyDataSetChanged();artistSongRows.setPage(page.songs);
                selectArtistTab(preferSongs||artistAlbums.isEmpty(),true);
                // Playback may have advanced while this page had priority.
                preparePlayingArtist();
            }
            public void onError(String message){
                if(generation!=browseGeneration||screen!=Screen.ARTIST)return;
                artistLoaded=true;playArtist.setEnabled(artistSongRows.getItemCount()>0);status.setText(message);
                preparePlayingArtist();
            }
        };
        if(refresh)playingArtist.leavePage();
        else if(playingArtist.open(id,callback))return;
        provider.artist(selectedArtist,callback);
    }
    private void loadAlbum(){
        if(selectedAlbum==null)return;
        final String id=selectedAlbum.id;long generation=++browseGeneration;albumLoaded=false;updateAlbumPage();status.setText("Loading album tracks…");
        provider.album(selectedAlbum,new NativeMusicProvider.Callback<NativeAlbumPage>(){
            public void onSuccess(NativeAlbumPage page){
                if(destroyed||generation!=browseGeneration||screen!=Screen.ALBUM||selectedAlbum==null||!id.equals(selectedAlbum.id))return;
                if(page.album!=null)selectedAlbum=page.album;
                albumTracks.clear();albumTracks.addAll(page.tracks);albumLoaded=true;albumComplete=page.complete;
                albumRows.notifyDataSetChanged();updateAlbumPage();
                refreshQueueArtwork(albumTracks);
                status.setText(albumTracks.isEmpty()?"No playable tracks found in this album.":page.complete?albumTracks.size()+" album tracks":"Partial album · "+albumTracks.size()+" loaded tracks · maximum 200");
                if(!albumTracks.isEmpty())focusTarget(playAlbum);
            }
            public void onError(String message){if(generation==browseGeneration&&screen==Screen.ALBUM){albumLoaded=true;status.setText(message);updateAlbumPage();}}
        });
    }
    private static String artworkAlbumKey(String album,String artist){
        return album.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," ")+"\n"
                +artist.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," ");
    }
    private boolean artworkRepairCurrent(long generation,String key){
        return generation==artworkRepairGeneration&&key.equals(pendingArtworkRepair)
                &&foreground&&!destroyed&&screen==Screen.NOW&&!videoMode&&playing!=null
                &&key.equals(artworkAlbumKey(playing.album,playing.artist));
    }
    private void cancelArtworkRepair(){
        artworkRepairGeneration++;
        if(!pendingArtworkRepair.isEmpty())artworkRepairAttempts.remove(pendingArtworkRepair);
        pendingArtworkRepair="";
    }
    private void maybeRepairMissingArtwork(){
        if(!pendingLinkEntry.isEmpty())return;
        if(!foreground||destroyed||screen!=Screen.NOW||videoMode||controller==null
                ||!controller.isPlaying()||playing==null||!playing.thumbnailUrl.isEmpty()
                ||playing.album.isEmpty()||playing.artist.isEmpty()){
            if(!pendingArtworkRepair.isEmpty())cancelArtworkRepair();
            return;
        }
        final String album=playing.album,artist=playing.artist,key=artworkAlbumKey(album,artist);
        if(key.equals(pendingArtworkRepair))return;
        if(!pendingArtworkRepair.isEmpty())cancelArtworkRepair();
        if(artworkRepairAttempts.contains(key))return;
        artworkRepairAttempts.add(key);
        while(artworkRepairAttempts.size()>16)artworkRepairAttempts.remove(artworkRepairAttempts.iterator().next());
        pendingArtworkRepair=key;final long generation=++artworkRepairGeneration;
        provider.searchAlbums(album+" "+artist,new NativeMusicProvider.Callback<List<NativeCollection>>(){
            public void onSuccess(List<NativeCollection> candidates){
                if(!artworkRepairCurrent(generation,key))return;
                NativeCollection matching=null;
                String expected=album.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," ");
                String expectedArtist=artist.trim().toLowerCase(java.util.Locale.ROOT);
                for(NativeCollection candidate:candidates){
                    if(candidate.kind==NativeCollection.Kind.ALBUM
                            &&candidate.title.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," ").equals(expected)
                            &&candidate.subtitle.toLowerCase(java.util.Locale.ROOT).contains(expectedArtist)){
                        matching=candidate;break;
                    }
                }
                if(matching==null){pendingArtworkRepair="";return;}
                provider.album(matching,new NativeMusicProvider.Callback<NativeAlbumPage>(){
                    public void onSuccess(NativeAlbumPage page){
                        if(!artworkRepairCurrent(generation,key))return;
                        pendingArtworkRepair="";refreshQueueArtwork(page.tracks);
                    }
                    public void onError(String message){if(artworkRepairCurrent(generation,key))pendingArtworkRepair="";}
                });
            }
            public void onError(String message){if(artworkRepairCurrent(generation,key))pendingArtworkRepair="";}
        });
    }
    private void refreshQueueArtwork(List<NativeTrack> tracks){
        if(controller==null||tracks.isEmpty())return;
        boolean hasArtwork=false;for(NativeTrack track:tracks)if(!track.thumbnailUrl.isEmpty()){hasArtwork=true;break;}
        if(!hasArtwork)return;
        try{
            controller.sendCustomCommand(NativePlaybackCommands.command(NativePlaybackCommands.REFRESH_ARTWORK),
                    NativePlaybackCommands.collectionArgs(tracks));
        }catch(IllegalArgumentException ignored){/* Optional metadata repair must not interrupt album browsing. */}
    }
    private void updateAlbumPage(){
        if(albumTitle==null)return;
        albumArt.load(selectedAlbum==null?"":selectedAlbum.thumbnailUrl);
        albumTitle.setText(selectedAlbum==null?"Album":selectedAlbum.title);
        albumSubtitle.setText(selectedAlbum==null?"":selectedAlbum.subtitle);
        if(playAlbum==null)return;
        boolean ready=albumLoaded&&!albumTracks.isEmpty();
        playAlbum.setEnabled(ready);nextAlbum.setEnabled(ready);addAlbum.setEnabled(ready);
        playAlbum.setText(albumComplete?"Play all":"Play loaded");
        nextAlbum.setText(albumComplete?"Play next":"Play next (loaded)");
        addAlbum.setText(albumComplete?"Add all to queue":"Add loaded tracks");
        albumNotice.setText(!albumComplete?"Partial album: only loaded tracks will be queued (maximum 200)."
                :"Play all replaces the queue. Next and Add keep your current track.");
    }
    private void queueAlbum(String action){
        if(controller==null){status.setText(R.string.player_connecting);return;}
        if(!albumLoaded||albumTracks.isEmpty()){status.setText("Wait for the album to load, then try again.");return;}
        try{
            Bundle args=NativePlaybackCommands.collectionArgs(new ArrayList<>(albumTracks));
            send(action,args,action.equals(NativePlaybackCommands.PLAY_COLLECTION)?"Playing "+selectedAlbum.title
                    :action.equals(NativePlaybackCommands.PLAY_NEXT_COLLECTION)?"Album will play next.":"Album added to your queue.");
            if(action.equals(NativePlaybackCommands.PLAY_COLLECTION))show(Screen.NOW,true);
        }catch(IllegalArgumentException invalid){status.setText("This album cannot be queued together. Choose individual tracks instead.");}
    }
    private static String musicCookies(){return CookieManager.getInstance().getCookie("https://music.youtube.com");}
    private boolean accountLiked(NativeTrack track){
        for(NativeTrack song:library)if(song.videoId.equals(track.videoId))return true;
        return false;
    }
    private void updateHeart(){
        boolean available=playing!=null;
        if(!available&&heart.hasFocus())focusTarget(play);
        heart.setEnabled(available);heart.setAlpha(available?1f:.4f);
        boolean saved=available&&favourites.contains(playing),liked=available&&accountLiked(playing);
        heart.setContentDescription(saved?"Remove from favourites":liked?"Liked on YouTube Music · Favourite options":"Add to favourites");
        if(heart.isSelected()!=(saved||liked)){
            heart.setSelected(saved||liked);
            NativeUi.replaceIcon(heart,heart.isSelected()?R.drawable.ic_heart_filled:R.drawable.ic_heart);
        }
    }
    private void toggleFavourite(){
        if(playing==null)return;
        boolean saved=favourites.contains(playing);
        if(!saved&&accountLiked(playing)){favouriteOptions();return;}
        changeFavourite(playing,!saved,FavouriteTarget.BOTH);
    }
    private void favouriteOptions(){
        NativeTrack track=playing;if(track==null)return;
        boolean saved=favourites.contains(track),liked=accountLiked(track);
        dialog(track.title,new String[]{saved?"Remove from TV Favourites":"Save to TV Favourites",
                liked?"Remove from Liked Songs":"Like on YouTube Music"},which->
                changeFavourite(track,which==0?!saved:!liked,which==0?FavouriteTarget.TV:FavouriteTarget.ACCOUNT));
    }
    private void favouriteNotice(String message){
        if(resumed)Toast.makeText(this,message,Toast.LENGTH_SHORT).show();
    }
    private void changeFavourite(NativeTrack track,boolean add,FavouriteTarget target){
        if(target!=FavouriteTarget.TV&&likeWriter!=null){favouriteNotice("Finishing the previous change…");return;}
        boolean local=target!=FavouriteTarget.ACCOUNT;
        String change=add?"Saved to TV Favourites":"Removed from TV Favourites";
        if(local){
            favourites.set(track,add);
            if(favouriteRows!=null)favouriteRows.updateSaved(track,add);
            updateHeart();updateHome();
            if(target==FavouriteTarget.TV){favouriteNotice(change);return;}
        }
        // Navigation cancels catalogue lookups. Keep this user-initiated write separate.
        likeWriter=new NativeMusicProvider(main,NativeTvActivity::musicCookies);
        likeWriter.setLiked(track.videoId,add,new NativeMusicProvider.Callback<Boolean>(){
            @Override public void onSuccess(Boolean signedIn){
                closeLikeWriter();
                if(!signedIn){
                    favouriteNotice(local?change+".":"Sign in to YouTube Music on the Account page.");
                    return;
                }
                // A library read started before this write can return stale likes.
                if(accountState==AccountPage.State.CHECKING)libraryGeneration++;
                accountState=AccountPage.State.CONNECTED;
                libraryRows.updateSaved(track,add);
                libraryMessage=library.isEmpty()?"No liked songs yet.":"Liked songs · "+library.size()+" tracks";
                libraryNeedsRefresh=true;
                updateHome();updateHeart();updateAccount();
                favouriteNotice((local?change+" · ":"")+(add?"Liked on YouTube Music":"Removed from Liked Songs"));
            }
            @Override public void onError(String message){
                closeLikeWriter();
                favouriteNotice((local?change+". ":"")+"Couldn’t sync with YouTube Music. Hold OK on the heart to retry.");
            }
        });
    }
    private void closeLikeWriter(){
        if(likeWriter!=null){likeWriter.close();likeWriter=null;}
    }

    // Library and profile requests share the TV sign-in. Public catalogue searches
    // cancel one another, so they must not own a pending account refresh.
    private NativeMusicProvider newLibraryProvider(){
        return new NativeMusicProvider(main,NativeTvActivity::musicCookies,debugRemote);
    }
    private void updateAccount(){
        if(screen!=Screen.ACCOUNT)return;
        account.bind(accountState,profile,library);
        // A library error alone cannot tell us whether the channel is signed in.
        if(profileRequested||(accountState!=AccountPage.State.CONNECTED
                &&accountState!=AccountPage.State.UNAVAILABLE))return;
        profileRequested=true;
        long generation=libraryGeneration;
        libraryProvider.accountProfile(new NativeMusicProvider.Callback<NativeMusicProvider.AccountProfile>(){
            public void onSuccess(NativeMusicProvider.AccountProfile result){
                if(destroyed||generation!=libraryGeneration)return;
                profile=result;updateAccount();
            }
            public void onError(String message){
                // A missing portrait or menu must not invalidate a successful liked-songs request.
                if(!destroyed&&generation==libraryGeneration&&screen==Screen.ACCOUNT
                        &&accountState==AccountPage.State.CONNECTED&&lastError.isEmpty())
                    status.setText(R.string.account_profile_unavailable);
            }
            public void onSignInRequired(boolean expired){
                if(!destroyed&&generation==libraryGeneration)signedOut(expired);
            }
        });
    }
    private void clearLibrary(){
        int count=library.size();
        if(count==0)return;
        library.clear();
        libraryRows.notifyItemRangeRemoved(0,count);
        updateHeart();
    }
    private void signedOut(boolean expired){
        accountState=expired?AccountPage.State.EXPIRED:AccountPage.State.SIGNED_OUT;
        profile=null;
        clearLibrary();
        libraryMessage=expired?"Open Account to sign in again.":"Sign in to see your liked songs on this TV.";
        updateHome();updateAccount();
    }
    private void loadLibrary(){
        libraryNeedsRefresh=false;
        long generation=++libraryGeneration;
        profile=null;profileRequested=false;accountState=AccountPage.State.CHECKING;
        libraryMessage="Loading your liked songs…";
        if(screen==Screen.ACCOUNT)status.setText(lastError);
        updateHome();updateAccount();
        libraryProvider.library(new NativeMusicProvider.Callback<List<NativeTrack>>(){
            public void onSuccess(List<NativeTrack> tracks){
                if(destroyed||isFinishing()||generation!=libraryGeneration)return;
                accountState=AccountPage.State.CONNECTED;
                library.clear();library.addAll(tracks);libraryRows.notifyDataSetChanged();
                libraryMessage=tracks.isEmpty()?"No liked songs yet. Search for your next listen.":"Liked songs · "+tracks.size()+" tracks";
                updateHome();updateHeart();updateAccount();
                if(screen==Screen.HOME&&homeSection==HomeSection.LIKES)status.setText(sleek||tracks.isEmpty()?"":tracks.size()+" liked songs · Hold OK for actions");
            }
            public void onSignInRequired(boolean expired){
                if(!destroyed&&generation==libraryGeneration)signedOut(expired);
            }
            public void onError(String message){
                if(destroyed||generation!=libraryGeneration)return;
                accountState=AccountPage.State.UNAVAILABLE;
                libraryMessage=message;updateHome();updateAccount();
                if(screen==Screen.HOME&&homeSection==HomeSection.LIKES&&!library.isEmpty())status.setText(message);
            }
        });
    }
    private void playbackOptions(){
        NativeTrack current=playing;
        String[] actions=current==null?new String[]{"Restart","Retry playback"}
                :new String[]{"Restart","Retry playback","Add to playlist"};
        dialog("Playback",actions,which->{
            if(which==0){if(controller!=null)controller.seekTo(0);}
            else if(which==1)retryPlayback();
            else saveSong(current);
        });
    }
    private void saveQueue(){
        List<NativeTrack> songs=new ArrayList<>();
        for(Entry entry:shownEntries())songs.add(entry.track);
        playlistEditor.choose(songs,saved->{});
    }
    private void saveSong(NativeTrack track){
        playlistEditor.choose(Collections.singletonList(track),saved->{});
    }
    private void trackActions(NativeTrack track){
        ArrayList<String> names=new ArrayList<>();names.add("Play now");names.add("Play next");names.add("Add to queue");
        names.add("Add to playlist");
        if(!track.artist.isEmpty())names.add("Search artist");if(!track.album.isEmpty())names.add("Search album");
        dialog(track.title,names.toArray(new String[0]),which->{
            if(which<3)queueTrack(track,new String[]{NativePlaybackCommands.PLAY_NOW,NativePlaybackCommands.PLAY_NEXT,NativePlaybackCommands.ADD_END}[which]);
            else if(which==3)saveSong(track);
            else if(which==4&&!track.artist.isEmpty())navigateSearch(track.artist,SearchKind.ARTISTS);
            else navigateSearch(track.album,SearchKind.ALBUMS);
        });
    }
    private void queueTrack(NativeTrack track,String action){
        cancelArtistPlay();
        if(controller==null){status.setText(R.string.player_connecting);return;}
        send(action,NativePlaybackCommands.trackArgs(track),action.equals(NativePlaybackCommands.PLAY_NEXT)?"Playing next: "+track.title
                :action.equals(NativePlaybackCommands.ADD_END)?"Added to queue: "+track.title:"");
        if(action.equals(NativePlaybackCommands.PLAY_NOW))show(Screen.NOW,true);
    }
    private void requestSnapshot(){
        if(!foreground||destroyed||controller==null)return;
        if(snapshotInFlight){snapshotPending=true;return;}
        snapshotInFlight=true;snapshotPending=false;
        ListenableFuture<SessionResult> future=controller.sendCustomCommand(NativePlaybackCommands.command(NativePlaybackCommands.SNAPSHOT),Bundle.EMPTY);
        future.addListener(()->{
            snapshotInFlight=false;if(!foreground||destroyed||controller==null||isFinishing())return;
            try{applySnapshot(future.get().extras);}catch(Exception ignored){}
            if(snapshotPending)requestSnapshot();
        },uiExecutor);
    }
    private void applySnapshot(Bundle snapshot){
        boolean canUndo=snapshot.getBoolean("canUndo",false);
        if(canUndo)undoButton.setEnabled(true);
        ArrayList<Bundle> data=snapshot.getParcelableArrayList("entries");
        if(data!=null){
            String previousCurrent=currentEntryId();entries.clear();
            for(Bundle item:data){NativeTrack track=NativeTrack.fromBundle(item.getBundle("track"));if(track!=null)entries.add(new Entry(item.getString("entryId",""),track,item.getBoolean("current"),item.getBoolean("past")));}
            if(!previousCurrent.equals(currentEntryId())){cancelPlayingLink();resolvedLinks=null;}
            if(!moving.isEmpty()&&!previousCurrent.equals(currentEntryId())){cancelMove();status.setText("The queue advanced. Move cancelled; choose the item again.");}
            if(moving.isEmpty())queueRows.refresh();
            playing=null;for(Entry entry:entries)if(entry.current){playing=entry.track;break;}
        }
        miniArt.load(playing==null?"":playing.thumbnailUrl);
        textChanged(miniTitle,playing==null?"Choose your next listen":playing.title);
        textChanged(miniArtist,playing==null?"":playing.artist);
        updateHome();updateHeart();
        if(!canUndo){
            if(undoButton.hasFocus())focusTarget(shuffleButton);
            undoButton.setEnabled(false);
        }
        videoMode=snapshot.getBoolean("video",videoMode);shuffle=snapshot.getBoolean("shuffle",shuffle);
        repeat=snapshot.getInt("repeat",repeat);background=snapshot.getBoolean("background",background);
        videoQuality=snapshot.getInt("videoQuality",videoQuality);
        String error=snapshot.getString("error","");if(error.isEmpty())error=actionError;lastError=error;
        if(!error.isEmpty()){status.setText(error);status.setVisibility(fullscreen?View.GONE:View.VISIBLE);}
        else if(screen==Screen.NOW&&pendingLinkEntry.isEmpty())status.setText("");
        textChanged(backgroundValue,background?"On":"Off");
        textChanged(shuffleButton,shuffle?"Shuffle on":"Shuffle off");
        if(quietButtons!=null){
            shuffleButton.setSelected(shuffle);
            repeatButton.setSelected(repeat!=Player.REPEAT_MODE_OFF);
        }
        updateRepeat();
        updateNow();updateTransport();
    }
    private void send(String action,Bundle args,String success){
        if(controller==null){status.setText("Player is connecting…");return;}
        ListenableFuture<SessionResult> future=controller.sendCustomCommand(NativePlaybackCommands.command(action),args);
        future.addListener(()->{
            if(!foreground||destroyed||isFinishing())return;
            try{SessionResult result=future.get();
                String message=result.extras.getString("error","");
                if(result.resultCode!=SessionResult.RESULT_SUCCESS){actionError=message.isEmpty()?"That action is unavailable.":message;status.setText(actionError);status.setVisibility(View.VISIBLE);}
                else{actionError="";if(!success.isEmpty())status.setText(success);}
            }catch(Exception error){status.setText("The player could not complete that action.");}
            requestSnapshot();
        },uiExecutor);
    }
    private void preparePlayingArtist(){
        if(!resumed||!foreground||destroyed)return;
        boolean running=controller!=null&&controller.isPlaying();
        if(!running&&(screen!=Screen.NOW||fullscreen)){
            playingArtist.stop();
            return;
        }
        NativeTrack song=playing;
        if(song!=null&&song.artistId.isEmpty()&&resolvedLinks!=null&&song.videoId.equals(resolvedLinks.videoId))
            song=resolvedLinks;
        playingArtist.prepare(song,running);
    }
    private void updatePlayingLinks(){
        String release=NowPlayingLink.albumLabel(playing,resolvedLinks);
        boolean artist=playing!=null&&!playing.artist.isEmpty(),album=!release.isEmpty();
        boolean lostFocus=(!artist&&artistLink.hasFocus())||(!album&&albumLink.hasFocus());
        NativeCollection credit=artist?playingTarget(NativeCollection.Kind.ARTIST):null;
        artistLink.bind(artist?playing.artist:"",credit==null?"":credit.thumbnailUrl);
        albumLink.bind(release,album?playing.thumbnailUrl:"");
        if(sleek){
            sleekPlayer.credits(artist,album);
            if(lostFocus&&screen==Screen.NOW&&!fullscreen)focusTarget(play);
            return;
        }
        View first=artist?artistLink:album?albumLink:play;
        View last=album?albumLink:artist?artistLink:lyricsButton;
        artistLink.setNextFocusUpId(lyricsButton.getId());
        artistLink.setNextFocusDownId((album?albumLink:play).getId());
        albumLink.setNextFocusUpId((artist?artistLink:lyricsButton).getId());
        albumLink.setNextFocusDownId(play.getId());
        for(int i=0;i<nowControls.getChildCount();i++)nowControls.getChildAt(i).setNextFocusUpId(last.getId());
        for(int i=0;i<nowHeader.getChildCount();i++){
            View button=nowHeader.getChildAt(i);
            if(button.isFocusable())button.setNextFocusDownId(first.getId());
        }
        if(lostFocus&&screen==Screen.NOW&&!fullscreen)focusTarget(first);
    }
    private void updateNow(){
        if(nowTitle==null)return;
        if(!videoMode)dismissQualityDialog();
        if(fullscreen&&(!foreground||screen!=Screen.NOW||!videoMode||playing==null)){exitFullscreen(false);return;}
        updateVideoVisibility();maybeRepairMissingArtwork();
        fullScreenButton.setVisibility(videoMode&&playing!=null?View.VISIBLE:View.GONE);
        fullScreenButton.setEnabled(controller!=null&&playing!=null);
        qualityButton.setVisibility(videoMode&&playing!=null?View.VISIBLE:View.GONE);qualityButton.setEnabled(controller!=null);
        String songTitle=playing==null?"Choose a song in Search":playing.title;
        if(sleek)sleekPlayer.render(lyricsShown,videoMode,fullscreen,songTitle);
        else if(!songTitle.contentEquals(nowTitle.getText())){
            NativeUi.size(nowTitle,largeType?(songTitle.length()>26?34:44):(songTitle.length()>26?28:34));
            nowTitle.setText(songTitle);
        }
        textChanged(lyricsButton,lyricsShown?"Hide lyrics":"Lyrics");lyricsButton.setSelected(lyricsShown);
        textChanged(modeButton,videoMode?"Audio":"Video");
        String quality=videoQuality==0?"Quality · Auto":"Quality · "+videoQuality+"p";
        textChanged(qualityButton,quality);textChanged(fullscreenQuality,quality);
        lyrics.setVideoMode(videoMode);
        lyrics.setVisibility(lyricsShown&&!fullscreen?View.VISIBLE:View.GONE);
        preparePlayingArtist();updatePlayingLinks();
        if(!sleek)sizeMediaFrame();
        updateLyrics();
        artwork.setVisibility(videoMode?View.GONE:View.VISIBLE);video.setVisibility(videoMode?View.VISIBLE:View.GONE);
        if(screen==Screen.NOW&&foreground&&!fullscreen&&(!videoMode||coverBackdrop!=null))
            artwork.load(playing==null?"":playing.thumbnailUrl,videoMode);
        else if(videoMode)artwork.stopLoading();
        if(controller!=null&&screen==Screen.NOW&&videoMode&&foreground){if(!surfaceAttached){controller.setVideoSurfaceView(video);surfaceAttached=true;}}
        else detachVideo();
    }
    private void sizeMediaFrame(){
        if(mediaStage==null||mediaStage.getWidth()<1||mediaStage.getHeight()<1)return;
        int width=videoMode?mediaStage.getWidth():Math.min(mediaStage.getWidth(),mediaStage.getHeight());
        int height=videoMode?mediaStage.getHeight():width;
        boolean split=videoMode&&lyricsShown&&!fullscreen;
        int picture=split?Math.min(width*9/16,height*2/5):height;
        placeMedia(artFrame,width,picture,split?Gravity.TOP|Gravity.CENTER_HORIZONTAL:Gravity.CENTER);
        if(lyricsShown&&!fullscreen)placeMedia(lyrics,width,split?height-picture:height,
                split?Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL:Gravity.CENTER);
    }
    private void placeMedia(View view,int width,int height,int gravity){
        FrameLayout.LayoutParams bounds=(FrameLayout.LayoutParams)view.getLayoutParams();
        if(bounds.width!=width||bounds.height!=height||bounds.gravity!=gravity){
            bounds.width=width;bounds.height=height;bounds.gravity=gravity;view.setLayoutParams(bounds);
        }
    }
    private void toggleLyrics(){
        // A previous lyrics session can be hidden by another page or fullscreen video.
        if(screen!=Screen.NOW){lyricsShown=true;show(Screen.NOW,true);return;}
        if(fullscreen){lyricsShown=true;exitFullscreen(true);return;}
        if(lyrics.hasFocus())focusTarget(play);
        lyricsShown=!lyricsShown;
        updateNow();
    }
    private void updateLyrics(){
        boolean visible=screen==Screen.NOW&&lyricsShown&&resumed&&foreground&&!fullscreen;
        NativeTrack selected=playing;
        if(visible&&controller!=null){
            // Session snapshots and Media3 timeline events can arrive in either order.
            var item=controller.getCurrentMediaItem();
            if(item==null||!item.mediaId.equals(currentEntryId()))selected=null;
        }
        lyrics.showTrack(selected,visible);
    }
    private void updateTransport(){
        video.setKeepScreenOn(fullscreen&&foreground&&controller!=null&&controller.isPlaying());
        if(controller==null)return;
        boolean running=controller.isPlaying();
        NativeUi.playing(miniPlay,running);NativeUi.playing(play,running);
        long at=controller.getCurrentPosition(),duration=durationMs();
        // A restored queue is paused and may have no Media3 timeline until Play.
        if(duration<=0&&playing!=null&&controller.getPlaybackState()==Player.STATE_IDLE)
            duration=playing.durationSeconds*1000L;
        String elapsed=NativeUi.time(at),total=duration>0?NativeUi.time(duration):"—";
        if(!fullscreen&&!seeking){
            textChanged(time,elapsed);textChanged(endTime,total);
            seekTrack.showPosition(at,duration);
        }else if(fullscreen&&fullscreenControlsVisible&&!fullscreenSeeking){
            textChanged(fullscreenTime,elapsed+" / "+total);
            fullscreenTrack.showPosition(at,duration);
        }
        fitVideoFrame();
        String state=!lastError.isEmpty()?lastError:controller.getPlayerError()!=null?"Playback interrupted · Retry or choose another track."
                :controller.getPlaybackState()==Player.STATE_BUFFERING?"Getting your music ready…"
                :playing==null?"Nothing playing":(playing.type.label.isEmpty()?"Track":playing.type.label)
                +(running?"":" · Paused");
        if(videoMode&&playing!=null&&lastError.isEmpty()&&controller.getPlayerError()==null)state+=" · "+videoQualityStatus();
        if(playing!=null&&nowRepeat.isSelected()&&lastError.isEmpty())state+=" · "+nowRepeat.getContentDescription();
        if(sleek&&playing!=null&&!videoMode&&lastError.isEmpty()&&controller.getPlayerError()==null
                &&controller.getPlaybackState()!=Player.STATE_BUFFERING)state="Now playing";
        textChanged(playbackState,state);
        if(resumed&&screen==Screen.NOW&&lyricsShown&&!fullscreen)lyrics.updateClock();
        if(fullscreen){status.setVisibility(View.GONE);updateFullscreenTransport();}
    }
    private void fitVideoFrame(){
        if(controller==null||!videoMode||controller.getVideoSize().width<1||controller.getVideoSize().height<1)return;
        float aspect=controller.getVideoSize().width*controller.getVideoSize().pixelWidthHeightRatio/controller.getVideoSize().height;
        if(!Float.isFinite(aspect)||aspect<=0)return;
        int availableWidth=artFrame.getWidth(),availableHeight=artFrame.getHeight();
        if(availableWidth<1||availableHeight<1)return;
        int width=availableWidth,height=Math.round(width/aspect);
        if(height>availableHeight){height=availableHeight;width=Math.round(height*aspect);}
        FrameLayout.LayoutParams bounds=(FrameLayout.LayoutParams)video.getLayoutParams();
        if(bounds.width!=width||bounds.height!=height){bounds.width=width;bounds.height=height;bounds.gravity=Gravity.CENTER;video.setLayoutParams(bounds);}
    }
    private long durationMs(){if(controller==null)return 0;long d=controller.getDuration();return d==C.TIME_UNSET||d<0?0:d;}
    private void scheduleClock(){
        main.removeCallbacks(tick);
        boolean visible=resumed&&foreground&&screen==Screen.NOW&&controller!=null&&(!fullscreen||fullscreenControlsVisible);
        var engine=NativePlaybackService.foregroundPlayer();
        var waveform=engine==null?null:engine.setWaveformVisible(visible);
        boolean running=visible&&controller.isPlaying();
        LongSupplier clock=running&&durationMs()>0?wavePosition:null;
        seekTrack.bind(waveform,!fullscreen&&!seeking?clock:null);
        fullscreenTrack.bind(waveform,fullscreen&&!fullscreenSeeking?clock:null);
        if(running)main.postDelayed(tick,500);
    }
    private void createFullscreenOverlay(){
        fullscreenOverlay=new FrameLayout(this);fullscreenOverlay.setVisibility(View.GONE);
        LinearLayout panel=vertical();panel.setPadding(dp(24),dp(14),dp(24),dp(14));panel.setBackgroundColor((theme.panel&0xffffff)|0xf0000000);
        fullscreenTitle=NativeUi.text(this,"",20,theme.ink);NativeUi.heading(fullscreenTitle);fullscreenTitle.setSingleLine(true);
        panel.addView(fullscreenTitle,new LinearLayout.LayoutParams(-1,dp(34)));
        fullscreenState=NativeUi.text(this,"",12,theme.muted);fullscreenState.setMaxLines(2);
        panel.addView(fullscreenState,new LinearLayout.LayoutParams(-1,dp(34)));
        LinearLayout buttons=row();
        skip(buttons,-10);transport(buttons,"Previous",R.drawable.ic_previous,NativeUi.ICON_SIZE,this::previous);
        fullscreenPlay=transport(buttons,"Play",R.drawable.ic_play,44,this::togglePlay);
        transport(buttons,"Next",R.drawable.ic_next,NativeUi.ICON_SIZE,this::next);skip(buttons,10);
        fullscreenRetry=add(buttons,"Retry",()->send(NativePlaybackCommands.RETRY,Bundle.EMPTY,"Retrying playback…"));
        fullscreenRetry.setVisibility(View.GONE);
        fullscreenQuality=add(buttons,"Quality",this::showVideoQuality);
        Button exitFullScreen=add(buttons,"Exit full screen",()->exitFullscreen(true));
        panel.addView(buttons,new LinearLayout.LayoutParams(-1,dp(44)));
        LinearLayout rail=new LinearLayout(this);rail.setGravity(Gravity.CENTER_VERTICAL);rail.setBaselineAligned(false);
        fullscreenTime=NativeUi.text(this,"",13,theme.ink);fullscreenTime.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        fullscreenTime.setTextDirection(View.TEXT_DIRECTION_LTR);fullscreenTime.setSingleLine(true);fullscreenTime.setHorizontallyScrolling(false);
        rail.addView(fullscreenTime,new LinearLayout.LayoutParams(dp(115),dp(38)));
        fullscreenSeek=new SeekBar(this);fullscreenTrack=styleSeek(fullscreenSeek);
        fullscreenSeek.setNextFocusUpId(fullscreenPlay.getId());fullscreenSeek.setNextFocusDownId(exitFullScreen.getId());
        rail.addView(fullscreenSeek,new LinearLayout.LayoutParams(0,dp(38),1));panel.addView(rail,new LinearLayout.LayoutParams(-1,dp(38)));
        for(int index=0;index<buttons.getChildCount();index++){
            View button=buttons.getChildAt(index);if(!button.isFocusable())continue;
            button.setNextFocusUpId(View.NO_ID);button.setNextFocusDownId(fullscreenSeek.getId());
        }
        fullscreenOverlay.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    }
    private void enterFullscreen(){
        if(fullscreen||!foreground||screen!=Screen.NOW||!videoMode||playing==null||controller==null)return;
        cancelPlayingLink();fullscreen=true;previousSystemUi=getWindow().getDecorView().getSystemUiVisibility();
        fullscreenWasPlaying=controller.isPlaying();fullscreenHadError=fullscreenHasError();
        applyFullscreenLayout();lyrics.stop();artwork.stopLoading();updateNow();updateTransport();showFullscreenControls(true);
    }
    private void exitFullscreen(boolean restoreFocus){
        if(!fullscreen)return;
        fullscreen=false;fullscreenControlsVisible=false;fullscreenSeeking=false;main.removeCallbacks(hideFullscreenControlsTask);
        content.removeView(fullscreenOverlay);fullscreenOverlay.setVisibility(View.GONE);
        applyFullscreenLayout();getWindow().getDecorView().setSystemUiVisibility(previousSystemUi);
        updateNow();updateTransport();scheduleClock();
        if(restoreFocus&&foreground&&screen==Screen.NOW)main.post(()->{if(!fullscreen&&foreground&&fullScreenButton.isShown())focusTarget(fullScreenButton);});
    }
    private void updatePlayerBackground(){
        if(fullscreen){
            if(coverBackdrop!=null)coverBackdrop.finish();
            root.setBackgroundColor(android.graphics.Color.BLACK);
        }else if(sleek)root.setBackground(null);
        else root.setBackground(coverBackdrop!=null?coverBackdrop:theme.backdrop(dp(590)));
    }
    private void applyFullscreenLayout(){
        int side=fullscreen?0:dp(26);
        content.setPadding(side,fullscreen?0:dp(20),side,0);
        updatePlayerBackground();
        if(sleek){
            updateMast();
        }else{
            for(View view:new View[]{header,nav,nowHeader,nowIdentity})view.setVisibility(fullscreen?View.GONE:View.VISIBLE);
            mini.setVisibility(screen==Screen.NOW?View.GONE:View.VISIBLE);
        }
        status.setVisibility(fullscreen?View.GONE:View.VISIBLE);
        lyrics.setVisibility(!fullscreen&&lyricsShown?View.VISIBLE:View.GONE);
        artFrame.setBackground(fullscreen?null:NativeUi.shape(this,theme.panel,12,theme.line));
        mediaStage.setFocusable(fullscreen);mediaStage.setFocusableInTouchMode(fullscreen);
        if(fullscreen){
            if(fullscreenOverlay.getParent()==null)content.addView(fullscreenOverlay,new FrameLayout.LayoutParams(-1,-1));
            applyFullscreenSystemUi();
        }
        root.requestLayout();
    }
    private void applyFullscreenSystemUi(){
        if(fullscreen)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                |View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                |View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        if(!focused)finishOkHold(false);
        super.onWindowFocusChanged(focused);if(focused&&fullscreen)applyFullscreenSystemUi();
    }
    private boolean fullscreenHasError(){return !lastError.isEmpty()||controller!=null&&controller.getPlayerError()!=null;}
    private void armFullscreenHide(){
        main.removeCallbacks(hideFullscreenControlsTask);
        if(fullscreen&&fullscreenControlsVisible&&foreground&&qualityDialog==null&&!fullscreenSeeking&&controller!=null&&controller.isPlaying()&&!fullscreenHasError())main.postDelayed(hideFullscreenControlsTask,5000);
    }
    private void showFullscreenControls(boolean transferFocus){
        if(!fullscreen)return;fullscreenControlsVisible=true;fullscreenOverlay.setVisibility(View.VISIBLE);mediaStage.setFocusable(false);
        if(transferFocus||!fullscreenOverlay.hasFocus())focusTarget(fullscreenPlay);
        updateTransport();scheduleClock();armFullscreenHide();
    }
    private void hideFullscreenControls(){
        if(!fullscreen)return;main.removeCallbacks(hideFullscreenControlsTask);
        fullscreenControlsVisible=false;fullscreenOverlay.setVisibility(View.GONE);mediaStage.setFocusable(true);focusTarget(mediaStage);
        scheduleClock();
    }
    private void updateFullscreenTransport(){
        if(!fullscreen||controller==null)return;
        textChanged(fullscreenTitle,playing==null?"":playing.title+(playing.artist.isEmpty()?"":" · "+playing.artist)
                +(playing.type.label.isEmpty()?"":" · "+playing.type.label));
        NativeUi.playing(fullscreenPlay,controller.isPlaying());
        boolean isPlaying=controller.isPlaying(),error=fullscreenHasError();
        boolean reveal=fullscreenWasPlaying&&!isPlaying||!fullscreenHadError&&error;
        boolean resume=!fullscreenWasPlaying&&isPlaying;
        fullscreenWasPlaying=isPlaying;fullscreenHadError=error;
        fullscreenRetry.setVisibility(error?View.VISIBLE:View.GONE);
        textChanged(fullscreenState,videoQualityStatus()+" · "+(error?playbackState.getText().toString():controller.getPlaybackState()==Player.STATE_BUFFERING?"Getting your video ready…"
                :!isPlaying?"Paused · Left/Right on the seek rail skips 10s. Back hides controls; Back again exits."
                :"Left/Right seeks when controls are hidden. Back hides controls; Back again exits."));
        if(!isPlaying||error)main.removeCallbacks(hideFullscreenControlsTask);
        if(reveal&&!fullscreenControlsVisible)showFullscreenControls(true);
        else if(resume&&fullscreenControlsVisible)armFullscreenHide();
    }
    private String videoQualityStatus(){
        String requested=videoQuality==0?"Auto ≤720p":videoQuality+"p max";
        if(controller==null||!videoMode)return requested;
        int width=controller.getVideoSize().width,height=controller.getVideoSize().height;
        return width>0&&height>0?requested+" · "+width+"×"+height:requested+" · Loading video…";
    }
    private void showVideoQuality(){
        if(!foreground||destroyed||screen!=Screen.NOW||!videoMode||controller==null||qualityDialog!=null)return;
        main.removeCallbacks(hideFullscreenControlsTask);
        final int[] choices={0,360,480,720,1080,2160};int checked=0;
        for(int index=0;index<choices.length;index++)if(choices[index]==videoQuality){checked=index;break;}
        String[] labels={"Auto · up to 720p","360p max · lower if unavailable","480p max · lower if unavailable",
                "720p max · lower if unavailable","1080p max · lower if unavailable","4K (2160p) max · lower if unavailable"};
        qualityDialog=choices("Maximum video quality",labels,checked,which->
                send(NativePlaybackCommands.SET_VIDEO_QUALITY,NativePlaybackCommands.videoQualityArgs(choices[which]),""));
        qualityDialog.setOnDismissListener(dialog->{
            qualityDialog=null;
            main.post(()->{
                if(!foreground||destroyed||screen!=Screen.NOW||!videoMode)return;
                if(fullscreen){showFullscreenControls(false);focusTarget(fullscreenQuality);}
                else if(qualityButton.isShown())focusTarget(qualityButton);
            });
        });
        showPanel(qualityDialog);
    }
    private void dismissQualityDialog(){
        if(qualityDialog==null)return;
        AlertDialog dialog=qualityDialog;qualityDialog=null;dialog.setOnDismissListener(null);dialog.dismiss();
    }
    private boolean dispatchFullscreenKey(KeyEvent event,long press){
        if(!fullscreen||!foreground||!hasWindowFocus())return false;
        int key=event.getKeyCode();
        boolean backKey=key==KeyEvent.KEYCODE_BACK,menu=key==KeyEvent.KEYCODE_MENU;
        boolean arrows=key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN;
        boolean activate=key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&fullscreenControlsVisible)armFullscreenHide();
        if(backKey||menu||!fullscreenControlsVisible&&(arrows||activate)){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                heldShortcuts.add(press);
                if(backKey){if(fullscreenControlsVisible)hideFullscreenControls();else exitFullscreen(true);}
                else if(menu){if(fullscreenControlsVisible)hideFullscreenControls();else showFullscreenControls(true);}
                else if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)seekRelative(key==KeyEvent.KEYCODE_DPAD_LEFT?-10_000:10_000);
                else showFullscreenControls(true);
            }
            return true;
        }
        return false;
    }
    private void togglePlay(){if(controller!=null){if(controller.isPlaying())controller.pause();else controller.play();}}
    private void next(){if(controller!=null&&controller.hasNextMediaItem())controller.seekToNextMediaItem();}
    private void previous(){if(controller!=null&&controller.hasPreviousMediaItem())controller.seekToPreviousMediaItem();}
    private void seekRelative(long delta){
        if(controller==null)return;
        long duration=durationMs();
        controller.seekTo(Math.max(0,Math.min(duration>0?duration:Long.MAX_VALUE,controller.getCurrentPosition()+delta)));
        updateTransport();
    }
    private void updateVideoVisibility(){
        if(controller==null)return;
        boolean shown=foreground&&screen==Screen.NOW&&videoMode;
        if(lastSentVideoVisible!=null&&lastSentVideoVisible==shown)return;
        lastSentVideoVisible=shown;
        controller.sendCustomCommand(NativePlaybackCommands.command(NativePlaybackCommands.VIDEO_VISIBLE),
                NativePlaybackCommands.boolArgs(shown));
    }
    private void detachVideo(){if(surfaceAttached&&controller!=null&&video!=null)controller.clearVideoSurfaceView(video);surfaceAttached=false;}
    private void queueActions(Entry entry){
        if(entry.current){
            dialog(entry.track.title,new String[]{"Restart","Next track","Add to playlist"},which->{
                if(which==0){if(controller!=null)controller.seekTo(0);}
                else if(which==1)next();
                else saveSong(entry.track);
            });
            return;
        }
        dialog(entry.track.title,new String[]{"Play this entry","Move","Remove","Add to playlist"},which->{
            if(which==0)playEntry(entry.id);else if(which==1)startMove(entry);
            else if(which==2)removeEntry(entry);else saveSong(entry.track);
        });
    }
    private void playEntry(String id){
        if(controller==null)return;for(int i=0;i<controller.getMediaItemCount();i++){
            MediaItem item=controller.getMediaItemAt(i);if(id.equals(item.mediaId)){controller.seekToDefaultPosition(i);controller.play();show(Screen.NOW,true);return;}
        }
        status.setText("This queue entry is no longer available.");
    }
    private List<Entry> shownEntries(){
        ArrayList<Entry> shown=new ArrayList<>();for(Entry entry:moving.isEmpty()?entries:draft)if(!entry.past)shown.add(entry);return shown;
    }
    private String currentEntryId(){for(Entry entry:entries)if(entry.current)return entry.id;return "";}
    private void startMove(Entry entry){
        if(entry.current||entry.past)return;moving=entry.id;moveCurrent=currentEntryId();draft.clear();draft.addAll(entries);
        queueHint.setText("↑ ↓ move  ·  OK saves  ·  Back cancels  ·  "+entry.track.title);queueRows.refresh();queueList.postDelayed(()->focusMovingRow(),32);
    }
    private void moveDraft(int delta){
        int at=-1;for(int i=0;i<draft.size();i++)if(moving.equals(draft.get(i).id)){at=i;break;}
        int target=at+delta;
        if(at<0||target<0||target>=draft.size()||draft.get(target).current||draft.get(target).past)return;
        Entry entry=draft.remove(at);draft.add(target,entry);queueRows.refresh();
        List<Entry> shown=shownEntries();for(int i=0;i<shown.size();i++)if(moving.equals(shown.get(i).id)){focusRow(queueList,i,false,0);break;}
    }
    private void focusMovingRow(){
        if(moving.isEmpty()||screen!=Screen.QUEUE)return;
        List<Entry> shown=shownEntries();for(int index=0;index<shown.size();index++)
            if(moving.equals(shown.get(index).id)){focusRow(queueList,index,false,0);return;}
    }
    private void rememberNavigation(){
        back.addLast(captureNavigation());while(back.size()>32)back.removeFirst();forward.clear();
    }
    private RecyclerView visibleList(){
        if(screen==Screen.FAVOURITES)return favouritesList;
        return screen==Screen.HOME?libraryList:screen==Screen.SEARCH?resultList:screen==Screen.ARTIST?artistList:screen==Screen.ALBUM?albumList:screen==Screen.QUEUE?queueList:null;
    }
    private NavigationState captureNavigation(){
        NavigationState state=new NavigationState();state.screen=screen;state.kind=searchKind;state.query=search.getText().toString();
        state.artist=selectedArtist;state.album=selectedAlbum;state.loaded=screen==Screen.SEARCH?searchLoaded:screen==Screen.ARTIST?artistLoaded:screen==Screen.ALBUM?albumLoaded:true;
        state.complete=screen==Screen.ARTIST?artistComplete:albumComplete;
        if(screen==Screen.SEARCH){state.songs=searchRows.page;state.collections=new ArrayList<>(searchCollections);}
        if(screen==Screen.ARTIST){
            state.songs=artistSongRows.page;state.showSongs=showingArtistSongs;
            state.collections=new ArrayList<>(artistAlbums);
        }
        if(screen==Screen.ALBUM)state.tracks=new ArrayList<>(albumTracks);
        if(screen==Screen.HOME)state.homeSection=homeSection;
        state.focus=getCurrentFocus();
        if(screen==Screen.PLAYLISTS){
            state.playlistId=playlists.id;
            RecyclerView list=playlists.list;
            RecyclerView.ViewHolder holder=state.focus==null?null:list.findContainingViewHolder(state.focus);
            if(holder instanceof TrackHolder){
                state.position=holder.getBindingAdapterPosition();
                state.action=state.focus==((TrackHolder)holder).actions;
                if(state.position>=0&&state.position<playlists.index.size())state.playlistRow=playlists.index.get(state.position).id;
                state.focus=null;
            }
            return state;
        }
        RecyclerView list=visibleList();
        if(list!=null&&list.getLayoutManager()!=null){
            state.scroll=list.getLayoutManager().onSaveInstanceState();
            RecyclerView.ViewHolder holder=state.focus==null?null:list.findContainingViewHolder(state.focus);
            if(holder!=null){state.position=holder.getBindingAdapterPosition();state.action=holder instanceof TrackHolder&&state.focus==((TrackHolder)holder).actions;}
        }
        if(screen==Screen.HOME&&homeSection==HomeSection.ARTISTS&&state.position>=0)
            state.followedId=followedRows.items.get(state.position).id;
        if(screen==Screen.FAVOURITES&&state.position>=0)state.favouriteId=favouriteRows.tracks.get(state.position).videoId;
        return state;
    }
    private void restoreNavigation(NavigationState state){
        searchGeneration++;browseGeneration++;restoringNavigation=true;
        if(state.screen==Screen.SEARCH){
            searchKind=state.kind;search.setText(state.query);searchLoaded=state.loaded;
            searchRows.setPage(state.songs);searchCollections.clear();searchCollections.addAll(state.collections);
            collectionSearchRows.notifyDataSetChanged();
            resultList.setAdapter(searchKind.tracks()?searchRows:collectionSearchRows);styleSearchFilters();
        }else if(state.screen==Screen.ARTIST){
            selectedArtist=state.artist;artistAlbums.clear();artistAlbums.addAll(state.collections);artistLoaded=state.loaded;artistComplete=state.complete;
            artistSongRows.setPage(state.songs);selectArtistTab(state.showSongs,false);
            artistAlbumRows.notifyDataSetChanged();if(selectedArtist!=null){updateArtistPage();}
        }else if(state.screen==Screen.ALBUM){
            selectedAlbum=state.album;albumTracks.clear();albumTracks.addAll(state.tracks);albumLoaded=state.loaded;albumComplete=state.complete;
            albumRows.notifyDataSetChanged();updateAlbumPage();
        }
        if(state.screen==Screen.HOME){
            selectHomeSection(state.homeSection);
            if(state.followedId!=null){
                // Artists may have moved alphabetically or been unfollowed while away.
                List<NativeCollection> artists=followedRows.items;
                state.position=Math.min(state.position,artists.size()-1);
                for(int i=0;i<artists.size();i++)if(artists.get(i).id.equals(state.followedId)){state.position=i;break;}
                if(state.position<0)state.focus=followedTab;
            }
        }
        show(state.screen,false);restoringNavigation=false;
        if(state.screen==Screen.PLAYLISTS){playlists.enter(state);return;}
        if(state.loaded&&lastError.isEmpty()){
            if(screen==Screen.SEARCH)status.setText((searchKind.tracks()?results.size():searchCollections.size())+" "+searchKind.name().toLowerCase(java.util.Locale.ROOT)+" · "+state.query);
            else if(screen==Screen.ARTIST)status.setText(artistStatus());
            else if(screen==Screen.ALBUM)status.setText(albumComplete?albumTracks.size()+" album tracks":"Partial album · "+albumTracks.size()+" loaded tracks · maximum 200");
        }
        RecyclerView list=visibleList();
        if(list!=null&&state.scroll!=null&&list.getLayoutManager()!=null)list.getLayoutManager().onRestoreInstanceState(state.scroll);
        if(state.favouriteId!=null){
            // Saving another song can shift the sorted grid. If removed, focus its neighbour.
            int position=Math.min(state.position,favouriteRows.getItemCount()-1);
            for(int i=0;i<favouriteRows.getItemCount();i++){
                if(state.favouriteId.equals(favouriteRows.tracks.get(i).videoId)){position=i;break;}
            }
            if(position<0)focusTarget(firstFocus.get(screen));
            else restoreRowFocus(list,position,state.action,0);
        }else if(state.position>=0&&list!=null)restoreRowFocus(list,state.position,state.action,0);
        else if(state.focus!=null)content.post(()->{
            if(screen!=state.screen)return;
            if(state.focus.isShown())focusTarget(state.focus);
            else if(screen==Screen.NOW)focusTarget(play);
            else content.requestFocus(View.FOCUS_DOWN);
        });
        if(!state.loaded){if(screen==Screen.SEARCH&&!state.query.trim().isEmpty())runSearch();else if(screen==Screen.ARTIST)loadArtist();else if(screen==Screen.ALBUM)loadAlbum();}
    }
    private void restoreRowFocus(RecyclerView list,int position,boolean actions,int attempt){
        list.post(()->{
            if(destroyed||!foreground||!list.isShown())return;
            RecyclerView.ViewHolder holder=list.findViewHolderForAdapterPosition(position);
            if(holder instanceof TrackHolder)focusTarget(actions?((TrackHolder)holder).actions:((TrackHolder)holder).main);
            else if(holder instanceof MoreHolder)focusTarget(holder.itemView);
            else if(attempt<3&&list.getAdapter()!=null&&position<list.getAdapter().getItemCount()){
                // Back during a D-pad scroll can save a viewport just above the selected row.
                list.scrollToPosition(position);
                list.postOnAnimation(()->restoreRowFocus(list,position,actions,attempt+1));
            }
        });
    }
    private static final class NavigationState {
        String playlistId="",playlistRow="";
        Screen screen;SearchKind kind;String query="";NativeCollection artist,album;
        HomeSection homeSection;String followedId;
        NativeSongPage songs;boolean showSongs;
        List<NativeTrack> tracks=new ArrayList<>();List<NativeCollection> collections=new ArrayList<>();
        boolean loaded,complete,action;int position=-1;Parcelable scroll;View focus;
        String favouriteId;
    }
    private static void focusTarget(View target){
        target.setFocusableInTouchMode(true);
        if(!target.requestFocusFromTouch())target.requestFocus();
    }
    private void focusRow(RecyclerView list,int position,boolean trackRow,int attempt){
        list.post(()->{
            if(destroyed||!foreground||!list.isShown())return;
            list.scrollToPosition(position);
            RecyclerView.ViewHolder holder=list.findViewHolderForAdapterPosition(position);
            View target=holder instanceof MoreHolder?holder.itemView
                    :trackRow&&holder instanceof TrackHolder?((TrackHolder)holder).main
                    :!trackRow&&holder instanceof QueueHolder?((QueueHolder)holder).main:null;
            if(target!=null)focusTarget(target);
            else if(attempt<2)list.postDelayed(()->focusRow(list,position,trackRow,attempt+1),32);
        });
    }
    private void commitMove(){
        if(!moveCurrent.equals(currentEntryId())){cancelMove();status.setText("The queue changed. Choose the item again.");return;}
        String entryId=moving,before="";
        for(int i=0;i<draft.size();i++)if(entryId.equals(draft.get(i).id)&&i+1<draft.size()){before=draft.get(i+1).id;break;}
        cancelMove();send(NativePlaybackCommands.MOVE,NativePlaybackCommands.moveArgs(entryId,before),"Queue updated.");
    }
    private void cancelMove(){moving="";draft.clear();queueRows.refresh();}
    private void clearUpcoming(){
        ArrayList<Entry> removing=new ArrayList<>();for(Entry entry:entries)if(!entry.current&&!entry.past)removing.add(entry);
        if(removing.isEmpty()){status.setText("No upcoming tracks to clear.");return;}
        showPanel(new AlertDialog.Builder(this,R.style.AppDialogTheme).setTitle("Clear upcoming music?").setMessage("The current track keeps playing.")
                .setNegativeButton("Keep queue",null).setPositiveButton("Clear", (d,w)->{
                    send(NativePlaybackCommands.CLEAR_UPCOMING,Bundle.EMPTY,"Upcoming music cleared. Undo restores it.");
                }).create());
    }
    private void signIn(){
        hideKeyboard();
        Intent intent=new Intent(this,SignInActivity.class);
        if(accountState.signedIn(profile))intent.putExtra(SignInActivity.CHOOSE_ACCOUNT,true);
        startActivityForResult(intent,REQUEST_SIGN_IN);
    }
    private void startVoiceSearch(){
        if(voiceInFlight||screen!=Screen.SEARCH||destroyed||!foreground)return;
        hideKeyboard();
        if(!NativeVoiceSearch.isAvailable(this)){showVoiceFallback("Voice search is unavailable on this TV. Use Keyboard instead.");return;}
        voiceInFlight=true;voiceButton.setEnabled(false);
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},REQUEST_VOICE_PERMISSION);
            return;
        }
        beginNativeVoice();
    }
    private void beginNativeVoice(){
        if(!voiceInFlight||!foreground||destroyed||screen!=Screen.SEARCH)return;
        MediaItem current=controller==null?null:controller.getCurrentMediaItem();
        resumeAfterVoice=current!=null&&controller.getPlayWhenReady();voiceEntryId=current==null?"":current.mediaId;voiceResumeReady=false;
        // Quiet this player even when the recognition UI is a translucent window.
        if(controller!=null&&resumeAfterVoice)controller.pause();
        LinearLayout panel=vertical();panel.setPadding(dp(24),dp(12),dp(24),dp(12));
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        voiceStatus=NativeUi.text(this,"Getting the microphone ready…",16,theme.ink);
        voiceStatus.setGravity(Gravity.CENTER);NativeUi.heading(voiceStatus);
        panel.addView(voiceStatus,new LinearLayout.LayoutParams(-1,dp(48)));
        ImageView mic=new ImageView(this);
        mic.setImageResource(R.drawable.ic_voice);mic.setPadding(dp(18),dp(18),dp(18),dp(18));
        mic.setBackground(NativeUi.shape(this,theme.accent,32,0));panel.addView(mic,box(64,64));
        TextView hint=NativeUi.text(this,"Say a song, artist or album name.",12,theme.muted);
        hint.setGravity(Gravity.CENTER);
        panel.addView(hint,new LinearLayout.LayoutParams(-1,dp(32)));
        voiceLevel=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);voiceLevel.setMax(100);voiceLevel.setIndeterminate(false);
        voiceLevel.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent));
        panel.addView(voiceLevel,new LinearLayout.LayoutParams(-1,dp(8)));
        voiceDialog=new AlertDialog.Builder(this,dev.ytmusictv.R.style.AppDialogTheme).setView(panel)
                .setNegativeButton("Cancel",(dialog,which)->cancelNativeVoice(true,true))
                .setPositiveButton("Keyboard",(dialog,which)->{cancelNativeVoice(true,false);openVoiceKeyboard();}).create();
        voiceDialog.setOnCancelListener(dialog->cancelNativeVoice(true,true));showPanel(voiceDialog);
        voiceSearch=new NativeVoiceSearch(this,new NativeVoiceSearch.Callback(){
            public void onReady(){if(voiceInFlight&&voiceStatus!=null)voiceStatus.setText("Listening…");}
            public void onSpeech(){if(voiceInFlight&&voiceStatus!=null)voiceStatus.setText("Hearing your voice…");}
            public void onLevel(float level){
                long now=android.os.SystemClock.uptimeMillis();
                if(voiceInFlight&&voiceLevel!=null&&now-voiceLevelAt>=100){voiceLevelAt=now;voiceLevel.setProgress(Math.max(0,Math.min(100,Math.round((level+2)*8))),false);}
            }
            public void onResult(List<String> candidates){finishNativeVoice(candidates,0);}
            public void onError(int error){finishNativeVoice(null,error);}
        });
        voiceSearch.start();
    }
    private static String firstVoiceText(List<String> candidates){
        if(candidates!=null)for(String candidate:candidates){
            if(candidate==null)continue;candidate=candidate.trim();if(candidate.isEmpty())continue;
            int end=Math.min(256,candidate.length());
            if(end<candidate.length()&&end>0&&Character.isHighSurrogate(candidate.charAt(end-1)))end--;
            return candidate.substring(0,end);
        }
        return "";
    }
    private void stopVoiceResources(){
        NativeVoiceSearch active=voiceSearch;voiceSearch=null;if(active!=null)active.close();
        AlertDialog dialog=voiceDialog;voiceDialog=null;voiceStatus=null;voiceLevel=null;
        if(dialog!=null){dialog.setOnCancelListener(null);dialog.dismiss();}
        voiceInFlight=false;if(voiceButton!=null)voiceButton.setEnabled(true);
    }
    private void cancelNativeVoice(boolean resume,boolean focusButton){
        boolean wasActive=voiceInFlight||voiceSearch!=null;
        stopVoiceResources();
        if(resume&&wasActive){voiceResumeReady=true;resumeVoicePlayback();}
        else{resumeAfterVoice=false;voiceResumeReady=false;voiceEntryId="";}
        if(focusButton&&foreground&&screen==Screen.SEARCH){
            status.setVisibility(View.VISIBLE);status.setText("Voice search cancelled. Your search is unchanged.");
            voiceButton.post(()->{if(!destroyed&&screen==Screen.SEARCH)focusTarget(voiceButton);});
        }
    }
    private void finishNativeVoice(List<String> candidates,int error){
        if(!voiceInFlight)return;
        String spoken=firstVoiceText(candidates);stopVoiceResources();voiceResumeReady=true;resumeVoicePlayback();
        if(!foreground||destroyed||screen!=Screen.SEARCH)return;
        if(!spoken.isEmpty()){search.setText(spoken);search.setSelection(spoken.length());runSearch();return;}
        String message=error==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS?"Microphone access was not allowed. Use Keyboard or allow microphone access before trying Voice again."
                :error==SpeechRecognizer.ERROR_AUDIO?"The TV could not read the microphone. Use your TV keyboard’s microphone, or type your search."
                :error==SpeechRecognizer.ERROR_SPEECH_TIMEOUT||error==SpeechRecognizer.ERROR_NO_MATCH||error==0?"No speech was heard. Try Voice again, or use Keyboard."
                :error==SpeechRecognizer.ERROR_NETWORK||error==SpeechRecognizer.ERROR_NETWORK_TIMEOUT?"Voice search could not connect. Use Keyboard or try again."
                :"Voice search could not finish. Use Keyboard or try again.";
        showVoiceFallback(message);
    }
    private void showVoiceFallback(String message){
        if(!foreground||destroyed||screen!=Screen.SEARCH)return;
        status.setVisibility(View.VISIBLE);status.setText(message);
        voiceDialog=new AlertDialog.Builder(this,dev.ytmusictv.R.style.AppDialogTheme).setTitle("Voice search")
                .setMessage(message).setNegativeButton("Back",(dialog,which)->{
                    voiceDialog=null;voiceButton.post(()->focusTarget(voiceButton));
                }).setPositiveButton("Keyboard",(dialog,which)->{voiceDialog=null;openVoiceKeyboard();}).create();
        voiceDialog.setOnCancelListener(dialog->{voiceDialog=null;voiceButton.post(()->focusTarget(voiceButton));});showPanel(voiceDialog);
    }
    private void openVoiceKeyboard(){
        search.postDelayed(()->{
            if(foreground&&!destroyed&&screen==Screen.SEARCH){focusTarget(search);openKeyboard();}
        },80);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request!=REQUEST_VOICE_PERMISSION)return;
        boolean allowed=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
        if(!voiceInFlight||!foreground||destroyed||screen!=Screen.SEARCH){
            cancelNativeVoice(false,false);
            if(allowed&&foreground&&!destroyed&&screen==Screen.SEARCH){status.setVisibility(View.VISIBLE);status.setText("Microphone access is ready. Press Voice to search.");}
            return;
        }
        if(allowed)beginNativeVoice();
        else{cancelNativeVoice(false,false);showVoiceFallback("Microphone access was not allowed. You can search with Keyboard instead.");}
    }
    private void resumeVoicePlayback(){
        if(!voiceResumeReady||!foreground||controller==null)return;
        voiceResumeReady=false;boolean resume=resumeAfterVoice;resumeAfterVoice=false;
        String expected=voiceEntryId;voiceEntryId="";
        MediaItem current=controller.getCurrentMediaItem();
        if(resume&&current!=null&&expected.equals(current.mediaId))controller.play();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;covers.setRunning(true);refreshPreloads();
        if(screen==Screen.PLAYLISTS)playlists.reload();
        playlists.spotify.resume();
        if(screen==Screen.ARTIST)scheduleArtistSongs();
        if(screen==Screen.NOW){updateNow();updateTransport();}
        else preparePlayingArtist();
        scheduleClock();resumeVoicePlayback();
    }
    @Override protected void onPause(){
        finishOkHold(false);
        if(coverBackdrop!=null)coverBackdrop.finish();
        playlistEditor.leave();
        playlists.spotify.pause();
        if(phones!=null)phones.close();
        artistSongRows.stopPaging();
        cancelArtistPlay();
        cancelPlayingLink();playingArtist.stop();resumed=false;refreshPreloads();scheduleClock();lyrics.stop();covers.setRunning(false);
        super.onPause();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==REQUEST_SIGN_IN){
            closeLikeWriter();
            // Returning from the sign-in window is not proof of authentication.
            // Drop the previous channel and its bootstrap even if the window was cancelled.
            libraryProvider.close();libraryProvider=newLibraryProvider();
            clearLibrary();loadLibrary();
            if(screen==Screen.ARTIST&&selectedArtist!=null)loadArtist();
            else if(screen==Screen.ALBUM&&selectedAlbum!=null)loadAlbum();
            else if(screen==Screen.SEARCH&&!searchLoaded&&!search.getText().toString().trim().isEmpty())runSearch();
        }
    }
    private interface Choice {void select(int which);}
    private void dialog(String title,String[] labels,Choice choice){
        showPanel(choices(title,labels,-1,choice));
    }
    private AlertDialog choices(String name,String[] labels,int checked,Choice choice){
        LinearLayout panel=vertical();panel.setPadding(dp(20),dp(20),dp(20),dp(20));
        TextView heading=NativeUi.text(this,name,16,theme.ink);
        heading.setMaxLines(2);NativeUi.heading(heading);heading.setPadding(0,0,0,dp(12));
        panel.addView(heading,box(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(this,R.style.AppDialogTheme).setView(panel).create();
        for(int i=0;i<=labels.length;i++){
            final int index=i;
            Button item=NativeUi.button(this,i==labels.length?"Close":labels[i],()->{
                dialog.dismiss();if(index<labels.length)choice.select(index);
            });
            NativeUi.focusable(item,0,theme.card,6,0);
            item.setSelected(i==checked);item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            if(i==checked)item.setText("✓   "+labels[i]);
            panel.addView(item,box(-1,40));
            if(i==Math.max(0,checked))dialog.setOnShowListener(d->focusTarget(item));
        }
        return dialog;
    }
    void showPanel(AlertDialog dialog){
        dialog.show();
        if(dialog.getWindow()!=null){
            dialog.getWindow().setBackgroundDrawable(NativeUi.shape(this,theme.panel,18,theme.border));
            dialog.getWindow().setDimAmount(.82f);
            dialog.getWindow().setLayout(dp(420),ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        for(int which:new int[]{AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_POSITIVE}){
            Button b=dialog.getButton(which);if(b==null)continue;
            b.setAllCaps(false);b.setTextColor(theme.ink);NativeUi.size(b,13);
            if(quietButtons!=null)quietButtons.apply(b,QuietButtons.Kind.ACTION);
            else NativeUi.focusable(b,theme.panel,theme.card,NativeUi.ACTION_RADIUS,0);
            b.setPadding(dp(16),b.getPaddingTop(),dp(16),b.getPaddingBottom());
        }
    }
    private void openKeyboard(){InputMethodManager manager=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(manager!=null)manager.showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);}
    private void hideKeyboard(){if(search==null)return;InputMethodManager manager=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(manager!=null)manager.hideSoftInputFromWindow(search.getWindowToken(),0);}
    private void setChrome(boolean expanded,boolean transferFocus){
        if(sleek&&transferFocus){openLibraryDrawer();return;}
        if(sleek)expanded=true;
        chromeExpanded=expanded;
        if(!sleek)nav.getLayoutParams().width=dp(expanded?174:64);
        int inset=dp(expanded?10:8);nav.setPadding(inset,dp(10),inset,dp(10));
        controlsHandle.setContentDescription(sleek?"Resume saved queue":expanded?"Collapse":"Expand");
        controlsHandle.setTag(sleek?R.drawable.ic_queue:expanded?R.drawable.ic_collapse:R.drawable.ic_expand);
        ColorStateList tint=coverControls==null?NativeUi.navigationText(theme,theme.accent):coverControls.navigation;
        for(int i=0;i<nav.getChildCount();i++){
            if(!(nav.getChildAt(i) instanceof Button))continue;
            Button b=(Button)nav.getChildAt(i);
            b.setText(expanded?b.getContentDescription():"");
            b.setTextColor(tint);NativeUi.size(b,13);
            b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            b.setPadding(dp(expanded?14:15),0,dp(expanded?10:15),0);
            NativeUi.icon(b,(int)b.getTag(),18,expanded?12:0);
            b.setCompoundDrawableTintList(tint);NativeUi.focusable(b,0,theme.card,10,0);
            if(coverControls!=null)CoverControls.selectable(b,true);
        }
        if(sleek)return;
        ((GridLayoutManager)libraryList.getLayoutManager()).setSpanCount(expanded?5:6);
        if(favouritesList!=null)((GridLayoutManager)favouritesList.getLayoutManager()).setSpanCount(expanded?5:6);
        nav.requestLayout();
        getPreferences(MODE_PRIVATE).edit().putBoolean("nativeChromeExpanded",expanded).apply();
        if(transferFocus){
            if(expanded)focusTarget(destinations.containsKey(screen)?destinations.get(screen):controlsHandle);
            else content.requestFocus(View.FOCUS_DOWN);
        }
    }
    private boolean typing(){return getCurrentFocus() instanceof EditText;}
    private boolean canHoldOk(View target){
        // Keep song menus, favourite options, text entry and queue moves in charge of OK.
        return foreground&&resumed&&!destroyed&&hasWindowFocus()&&controller!=null&&playing!=null
                &&moving.isEmpty()&&voiceDialog==null&&target!=null&&target.isEnabled()
                &&!(target instanceof EditText)&&!target.isLongClickable();
    }
    private void finishOkHold(boolean toggle){
        View target=okTarget;
        if(target==null)return;
        okTarget=null;
        main.removeCallbacks(holdOk);
        // Suppress the pending click and swallow repeats and release for this physical press.
        target.cancelLongPress();
        target.setPressed(false);
        heldShortcuts.add(okPress);
        if(toggle&&target==getCurrentFocus()&&canHoldOk(target))togglePlay();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        int key=event.getKeyCode(),scan=event.getScanCode();
        boolean relevant=key==KeyEvent.KEYCODE_INFO||key==KeyEvent.KEYCODE_CAPTIONS
                ||key==KeyEvent.KEYCODE_SEARCH||key==KeyEvent.KEYCODE_EXPLORER
                ||scan==235||scan==358||scan==651;
        if(relevant&&debugRemote)Log.d("NativeRemote","code="+key+" scan="+scan+" action="+event.getAction()+" repeat="+event.getRepeatCount());
        long press=((long)event.getDeviceId()<<32)^((long)key<<16)^(scan&0xffffL);
        boolean firstDown=event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0;
        if(okTarget!=null){
            if(firstDown)finishOkHold(false);
            else if(press==okPress){
                if(event.isCanceled())finishOkHold(false);
                else if(event.isLongPress()||event.getEventTime()-event.getDownTime()>=ViewConfiguration.getLongPressTimeout())
                    finishOkHold(true);
                else if(event.getAction()==KeyEvent.ACTION_UP){
                    main.removeCallbacks(holdOk);
                    okTarget=null; // A tap follows the focused view's normal click path.
                }
            }
        }
        if(event.getAction()==KeyEvent.ACTION_UP&&heldShortcuts.remove(press))return true;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()>0&&heldShortcuts.contains(press))return true;
        if(firstDown)heldShortcuts.remove(press);
        if(!typing()&&!moving.isEmpty()){
            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT)return true;
            if(key==19||key==20||key==23||key==66||key==4){
                if(event.getAction()==KeyEvent.ACTION_DOWN){if(key==19||key==20)moveDraft(key==19?-1:1);else if(event.getRepeatCount()==0){if(key==4)cancelMove();else commitMove();}}
                return true;
            }
        }
        if(relevant&&foreground&&!destroyed&&hasWindowFocus()&&!typing()&&moving.isEmpty()&&voiceDialog==null){
            InputDevice device=event.getDevice();boolean tcl=device!=null&&"BT_RC813_MA".equals(device.getName());
            boolean keyboard=key==KeyEvent.KEYCODE_SEARCH||(tcl&&scan==235);
            boolean lyricsShortcut=key==KeyEvent.KEYCODE_INFO||key==KeyEvent.KEYCODE_CAPTIONS||(tcl&&scan==358);
            boolean openSearch=key==KeyEvent.KEYCODE_EXPLORER||(tcl&&scan==651);
            if((keyboard||lyricsShortcut||openSearch)&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                heldShortcuts.add(press);
                if(lyricsShortcut)toggleLyrics();
                else{if(screen!=Screen.SEARCH)selectSearchKind(SearchKind.SONGS,false);show(Screen.SEARCH,true);if(keyboard){focusTarget(search);openKeyboard();}}
                return true;
            }
        }
        // Hidden video controls reveal on key down. Arm the hold on their new focus target.
        boolean handled=dispatchFullscreenKey(event,press);
        if(firstDown&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER)&&canHoldOk(getCurrentFocus())){
            okPress=press;okTarget=getCurrentFocus();
            main.postDelayed(holdOk,ViewConfiguration.getLongPressTimeout());
        }
        if(handled)return true;
        if(!typing()&&(key==KeyEvent.KEYCODE_CHANNEL_UP||key==KeyEvent.KEYCODE_CHANNEL_DOWN)){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){if(key==KeyEvent.KEYCODE_CHANNEL_UP)next();else previous();}return true;
        }
        if(!typing()&&key==KeyEvent.KEYCODE_FORWARD){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&!forward.isEmpty()){back.addLast(captureNavigation());restoreNavigation(forward.removeLast());}return true;
        }
        if(!typing()&&(key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD||key==KeyEvent.KEYCODE_MEDIA_REWIND)){
            if(event.getAction()==KeyEvent.ACTION_DOWN)seekRelative(key==KeyEvent.KEYCODE_MEDIA_REWIND?-10_000:10_000);return true;
        }
        if(!typing()&&(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||key==KeyEvent.KEYCODE_MEDIA_PLAY||key==KeyEvent.KEYCODE_MEDIA_PAUSE
                ||key==KeyEvent.KEYCODE_MEDIA_NEXT||key==KeyEvent.KEYCODE_MEDIA_PREVIOUS||key==KeyEvent.KEYCODE_MEDIA_STOP)){
            if(controller!=null&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                if(key==KeyEvent.KEYCODE_MEDIA_NEXT)next();
                else if(key==KeyEvent.KEYCODE_MEDIA_PREVIOUS)previous();
                else if(key==KeyEvent.KEYCODE_MEDIA_PLAY)controller.play();
                else if(key==KeyEvent.KEYCODE_MEDIA_PAUSE)controller.pause();
                else if(key==KeyEvent.KEYCODE_MEDIA_STOP)controller.pause();
                else togglePlay();
            }return true;
        }
        if(!typing()&&key==KeyEvent.KEYCODE_MENU){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)setChrome(!chromeExpanded,true);return true;}
        return super.dispatchKeyEvent(event);
    }
    @Override public void onBackPressed(){
        if(!pendingLinkEntry.isEmpty()){cancelPlayingLink();return;}
        if(fullscreen){if(fullscreenControlsVisible)hideFullscreenControls();else exitFullscreen(true);return;}
        if(!moving.isEmpty()){cancelMove();return;}
        if(sleek&&screen==Screen.NOW&&lyricsShown){
            lyricsShown=false;updateNow();focusTarget(lyricsButton);return;
        }
        if(!back.isEmpty()){forward.addLast(captureNavigation());restoreNavigation(back.removeLast());}
        else super.onBackPressed();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(intent!=null&&intent.getBooleanExtra("native_debug_capture_video",false))captureDebugVideoFrame();
    }
    /** One-shot developer diagnostic of the video surface, never account/UI pixels. */
    private void captureDebugVideoFrame(){
        if((getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0
                ||!foreground||destroyed||screen!=Screen.NOW||!videoMode||videoCapturePending)return;
        int sourceWidth=video.getWidth(),sourceHeight=video.getHeight();
        if(sourceWidth<1||sourceHeight<1||!video.getHolder().getSurface().isValid()){
            Log.d("NativeVideoCapture","result=-1 width=0 height=0");return;
        }
        float ratio=Math.min(1f,320f/Math.max(sourceWidth,sourceHeight));
        int width=Math.max(1,Math.round(sourceWidth*ratio)),height=Math.max(1,Math.round(sourceHeight*ratio));
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        videoCapturePending=true;final int generation=videoCaptureGeneration;
        try{
            PixelCopy.request(video,bitmap,result->{
                if(result!=PixelCopy.SUCCESS||generation!=videoCaptureGeneration||!foreground||destroyed){
                    bitmap.recycle();videoCapturePending=false;
                    Log.d("NativeVideoCapture","result="+(result==PixelCopy.SUCCESS?-3:result)+" width="+width+" height="+height);return;
                }
                File temporary=new File(getFilesDir(),"native-video-frame.pending.png");
                File target=new File(getFilesDir(),"native-video-frame.png");
                new Thread(()->{
                    boolean written=false;
                    try(FileOutputStream output=new FileOutputStream(temporary)){
                        written=bitmap.compress(Bitmap.CompressFormat.PNG,100,output);
                    }catch(Exception ignored){}finally{bitmap.recycle();}
                    final boolean ready=written;
                    captureHandler.post(()->{
                        boolean current=generation==videoCaptureGeneration&&foreground&&!destroyed;
                        boolean saved=current&&ready&&temporary.renameTo(target);
                        if(!saved)temporary.delete();
                        videoCapturePending=false;
                        Log.d("NativeVideoCapture","result="+(saved?0:current?-2:-3)+" width="+width+" height="+height);
                    });
                },"NativeVideoCapture").start();
            },captureHandler);
        }catch(IllegalArgumentException invalid){
            bitmap.recycle();videoCapturePending=false;
            Log.d("NativeVideoCapture","result=-4 width="+width+" height="+height);
        }
    }
    @Override protected void onStart(){
        super.onStart();foreground=true;
        if(controller==null&&connection==null){
            SessionToken token=new SessionToken(this,new ComponentName(this,NativePlaybackService.class));
            connection=new MediaController.Builder(this,token).setListener(new MediaController.Listener(){
                @Override public ListenableFuture<SessionResult> onCustomCommand(MediaController source,SessionCommand command,Bundle args){
                    if(foreground&&NativePlaybackCommands.QUEUE_CHANGED.equals(command.customAction)&&!destroyed&&!isFinishing())applySnapshot(args);
                    return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                }
            }).buildAsync();
            connection.addListener(()->{
                if(destroyed||isFinishing())return;
                try{controller=connection.get();controller.addListener(playerListener);
                    send(NativePlaybackCommands.APP_FOREGROUND,NativePlaybackCommands.boolArgs(foreground),"");
                    if(!foreground)return;
                    refreshPreloads();
                    if(!sleek&&status.length()==0)status.setText("Ready to listen");requestSnapshot();updateTransport();updateNow();scheduleClock();resumeVoicePlayback();
                }catch(Exception error){status.setText("The player could not connect. Reopen Music to try again.");}
            },uiExecutor);
        }else{send(NativePlaybackCommands.APP_FOREGROUND,NativePlaybackCommands.boolArgs(true),"");requestSnapshot();updateNow();scheduleClock();}
    }
    @Override protected void onStop(){
        foreground=false;covers.setRunning(false);dismissQualityDialog();exitFullscreen(false);main.removeCallbacks(hideFullscreenControlsTask);cancelArtworkRepair();heldShortcuts.clear();cancelNativeVoice(false,false);videoCaptureGeneration++;main.removeCallbacks(tick);lyrics.stop();artwork.stopLoading();detachVideo();updateVideoVisibility();
        if(controller!=null&&!applyingAppearance)send(NativePlaybackCommands.APP_FOREGROUND,NativePlaybackCommands.boolArgs(false),"");
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("query",search.getText().toString());state.putBoolean("lyrics",lyricsShown);state.putString("searchKind",searchKind.name());state.putBoolean("appearance",applyingAppearance);}
    @Override protected void onDestroy(){
        if(coverBackdrop!=null)coverBackdrop.finish();
        if(libraryDrawer!=null)libraryDrawer.dismiss();
        if(appearanceDialog!=null)appearanceDialog.dismiss();
        playlists.spotify.close();
        playlistEditor.close();
        closeLikeWriter();
        destroyed=true;dismissQualityDialog();video.setKeepScreenOn(false);main.removeCallbacks(hideFullscreenControlsTask);cancelArtworkRepair();cancelNativeVoice(false,false);videoCaptureGeneration++;main.removeCallbacksAndMessages(null);playingArtist.close();provider.close();libraryProvider.close();lyrics.stop();covers.close();
        if(controller!=null)controller.removeListener(playerListener);
        if(connection!=null)MediaController.releaseFuture(connection);
        controller=null;super.onDestroy();
    }
    private static void textChanged(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    private int dp(float value){return NativeUi.dp(this,value);}
    static final class Entry{
        final String id;final NativeTrack track;final boolean current,past;
        Entry(String id,NativeTrack track,boolean current,boolean past){this.id=id;this.track=track;this.current=current;this.past=past;}

        Bundle shiftArgs(List<Entry> visible,int delta){
            // DiffUtil can retain this row's listeners across snapshots that recreate every Entry.
            int at=0;
            while(at<visible.size()&&!id.equals(visible.get(at).id))at++;
            if(at==visible.size()||visible.get(at).current)return null;
            int target=at+delta;
            if(target<0||target>=visible.size()||visible.get(target).current)return null;
            int before=delta<0?target:target+1;
            return NativePlaybackCommands.moveArgs(id,before<visible.size()?visible.get(before).id:"");
        }
    }
    private final class MoreHolder extends RecyclerView.ViewHolder{
        MoreHolder(Runnable more){
            super(NativeUi.button(NativeTvActivity.this,"Show more",more));
            itemView.setLayoutParams(new RecyclerView.LayoutParams(-1,dp(40)));
        }
    }
    private final class TrackRows extends RecyclerView.Adapter<RecyclerView.ViewHolder>{
        private final List<NativeTrack> tracks;
        private NativeSongPage page;
        private boolean loadingMore,requiresManualLoad;
        private long request;
        TrackRows(List<NativeTrack> tracks){this.tracks=tracks;}
        void updateSaved(NativeTrack track,boolean saved){
            int at=0;
            for(int i=0;i<tracks.size();i++){
                if(this==favouriteRows&&TvFavourites.ORDER.compare(tracks.get(i),track)<0)at++;
                if(!tracks.get(i).videoId.equals(track.videoId))continue;
                if(!saved){tracks.remove(i);notifyItemRemoved(i);}
                return;
            }
            if(!saved)return;
            tracks.add(at,track);notifyItemInserted(at);
        }
        void setPage(NativeSongPage songs){
            request++;loadingMore=false;requiresManualLoad=false;page=songs;
            tracks.clear();
            if(page!=null)tracks.addAll(page.tracks);
            notifyDataSetChanged();
            if(this==searchRows)refreshPreloads();
        }
        void stopPaging(){
            if(this==artistSongRows)main.removeCallbacks(loadNextArtistSongs);
            if(!loadingMore)return;
            if(this==artistSongRows)provider.cancelPending();
            request++;loadingMore=false;notifyItemChanged(tracks.size());
        }
        String songCount(){
            boolean showMore=page!=null&&page.hasMore()&&(this!=artistSongRows||requiresManualLoad);
            return tracks.size()+(this==searchRows&&searchKind==SearchKind.VIDEOS?" videos":" songs")+(showMore?" · Show more below":"");
        }
        private void more(){
            if(loadingMore||page==null||!page.hasMore())return;
            boolean artist=this==artistSongRows;
            if(artist&&!artistLoaded)return;
            if(artist)cancelArtistPlay();
            if(!artist&&!page.query.isEmpty()&&!page.query.equals(search.getText().toString().trim())){runSearch();return;}
            RecyclerView list=artist?artistList:resultList;
            int start=tracks.size();
            long token=++request;
            loadingMore=true;notifyItemChanged(start);
            if(!artist||requiresManualLoad)status.setText("Loading more results…");
            provider.moreSongs(page,new NativeMusicProvider.Callback<NativeSongPage>(){
                public void onSuccess(NativeSongPage next){
                    if(token!=request||destroyed||isFinishing())return;
                    RecyclerView.ViewHolder footer=list.findViewHolderForAdapterPosition(start);
                    boolean follow=footer!=null&&footer.itemView.hasFocus();
                    loadingMore=false;page=next;
                    int added=next.tracks.size()-start;
                    // Duplicate-only pages may still have a cursor. Don't chase it automatically.
                    requiresManualLoad=added==0&&next.hasMore();
                    tracks.addAll(next.tracks.subList(start,next.tracks.size()));
                    if(!artist&&start<3)refreshPreloads();
                    if(added>0)notifyItemRangeInserted(start,added);
                    if(next.hasMore())notifyItemChanged(tracks.size());
                    else notifyItemRemoved(tracks.size());
                    if(artist)playArtist.setEnabled(getItemCount()>0);
                    status.setText(added==0&&!next.hasMore()?"No more results.":songCount());
                    if(follow&&added>0)focusRow(list,start,true,0);
                    else if(follow&&!next.hasMore()&&start>0)focusRow(list,start-1,true,0);
                }
                public void onError(String message){
                    if(token!=request||destroyed||isFinishing())return;
                    loadingMore=false;requiresManualLoad=true;notifyItemChanged(start);
                    status.setText(message+" Select Show more to retry.");
                }
            });
        }
        @Override public int getItemViewType(int position){return position==tracks.size()?1:0;}
        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
            if(type==1)return new MoreHolder(this::more);
            TrackHolder holder=new TrackHolder(this==libraryRows||this==favouriteRows,42,RowAction.MENU);
            if(this==searchRows){
                holder.main.setOnFocusChangeListener(NativeTvActivity.this::searchFocusChanged);
                holder.actions.setOnFocusChangeListener(NativeTvActivity.this::searchFocusChanged);
            }
            return holder;
        }
        @Override public void onBindViewHolder(RecyclerView.ViewHolder row,int position){
            if(row instanceof MoreHolder){
                ((Button)row.itemView).setText(loadingMore?"Loading…":"Show more");
                return;
            }
            TrackHolder holder=(TrackHolder)row;
            if(this==searchRows)bindSearchFocus(holder,position);
            NativeTrack track=tracks.get(position);
            holder.title.setText((tracks==albumTracks?(position+1)+". ":"")+track.title);
            String detail=track.artist;
            if(this!=libraryRows&&this!=favouriteRows){
                if(track.durationSeconds>0)detail+=(detail.isEmpty()?"":" · ")+NativeUi.time(track.durationSeconds*1000L);
                if(this==searchRows&&!track.type.label.isEmpty())detail+=(detail.isEmpty()?"":" · ")+track.type.label;
                else if(track.isVideoSource)detail+=(detail.isEmpty()?"":" · ")+"Video";
                if(this==searchRows&&!track.album.isEmpty())detail+=" · "+track.album;
            }
            holder.detail.setText(detail);
            holder.art.load(track.thumbnailUrl);
            holder.main.setOnClickListener(v->queueTrack(track,NativePlaybackCommands.PLAY_NOW));
            holder.actions.setOnClickListener(v->trackActions(track));
            holder.main.setOnLongClickListener(v->{trackActions(track);return true;});
        }
        @Override public int getItemCount(){return tracks.size()+(page!=null&&page.hasMore()?1:0);}
    }
    private final class CollectionRows extends RecyclerView.Adapter<TrackHolder>{
        private final List<NativeCollection> items;
        CollectionRows(List<NativeCollection> items){this.items=items;}
        @Override public TrackHolder onCreateViewHolder(ViewGroup parent,int type){
            TrackHolder holder=new TrackHolder(this==followedRows,items==artistAlbums?56:42,RowAction.OPEN);
            if(this==followedRows){
                holder.actions.setVisibility(View.GONE);
                holder.main.setNextFocusRightId(View.NO_ID);
            }
            return holder;
        }
        @Override public void onBindViewHolder(TrackHolder holder,int position){
            if(this==collectionSearchRows)bindSearchFocus(holder,position);
            NativeCollection item=items.get(position);holder.title.setText(item.title);
            holder.detail.setText(item.subtitle.isEmpty()?(item.kind==NativeCollection.Kind.ARTIST?"Artist":"Album"):item.subtitle);
            holder.art.load(item.thumbnailUrl);
            holder.actions.setText("Open");holder.actions.setContentDescription("Open "+item.title);
            holder.main.setOnClickListener(v->openCollection(item));holder.actions.setOnClickListener(v->openCollection(item));
        }
        @Override public int getItemCount(){return items.size();}
    }
    private enum RowAction { OPEN, MENU, QUEUE }
    private class TrackHolder extends RecyclerView.ViewHolder{
        final LinearLayout main;
        final TextView title,detail;
        final Button actions;
        final NativeArtworkView art;
        TrackHolder(boolean card,int side,RowAction action){
            super(new LinearLayout(NativeTvActivity.this));
            LinearLayout container=(LinearLayout)itemView;container.setGravity(Gravity.CENTER_VERTICAL);container.setBaselineAligned(false);
            boolean shelf=sleek&&card;
            RecyclerView.LayoutParams p=new RecyclerView.LayoutParams(-1,dp(shelf?188:card?168:side+18));
            if(card)p.setMargins(dp(shelf?3:6),0,dp(shelf?3:6),dp(shelf?0:12));
            else{
                p.bottomMargin=dp(1);
                android.graphics.drawable.InsetDrawable divider=new android.graphics.drawable.InsetDrawable(
                        new android.graphics.drawable.ColorDrawable(theme.line),0,dp(side+17),0,0);
                container.setBackground(divider);
                container.setPadding(0,0,0,dp(1));
            }
            container.setLayoutParams(p);
            main=card?vertical():row();main.setGravity(Gravity.CENTER);
            main.setPadding(dp(card?6:10),card?dp(6):0,dp(card?6:10),card?dp(6):0);
            NativeUi.focusable(main,0,action==RowAction.QUEUE?theme.tint:theme.card,card?10:6,0);
            title=NativeUi.line(NativeTvActivity.this,"",card&&largeType?14:13,theme.ink);NativeUi.weight(title,600);
            detail=NativeUi.line(NativeTvActivity.this,"",card&&largeType?12:11,theme.muted);
            if(card){
                art=new NativeArtworkView(NativeTvActivity.this,covers,288);
                FrameLayout sleeve=new FrameLayout(NativeTvActivity.this);
                sleeve.addView(art,new FrameLayout.LayoutParams(-1,-1));
                actions=NativeUi.button(NativeTvActivity.this,"•••",()->{});
                if(quietButtons==null)NativeUi.iconButton(actions,true);
                else{
                    actions.setPadding(0,0,0,0);
                    quietButtons.apply(actions,QuietButtons.Kind.OVER_ART);
                }
                actions.setContentDescription("Actions");
                if(shelf){
                    // Keep the shortcut available on a focused card without covering every sleeve.
                    actions.setVisibility(View.INVISIBLE);
                    View.OnFocusChangeListener reveal=(v,focused)->main.post(()->{
                        if(actions.getVisibility()!=View.GONE)
                            actions.setVisibility(main.hasFocus()||actions.hasFocus()?View.VISIBLE:View.INVISIBLE);
                    });
                    main.setOnFocusChangeListener(reveal);actions.setOnFocusChangeListener(reveal);
                    NativeUi.size(title,largeType?15:12);NativeUi.size(detail,largeType?13:11);
                    title.setLetterSpacing(-.025f);
                }
                int edge=dp(NativeUi.ICON_SIZE);
                FrameLayout.LayoutParams menu=new FrameLayout.LayoutParams(edge,edge,Gravity.END|Gravity.BOTTOM);
                menu.setMarginEnd(dp(4));menu.bottomMargin=dp(4);sleeve.addView(actions,menu);
                main.setId(View.generateViewId());main.setNextFocusRightId(actions.getId());
                actions.setNextFocusLeftId(main.getId());main.addView(sleeve,shelf?box(-1,128):box(114,114));
                title.setPadding(0,dp(shelf?7:4),0,0);main.addView(title,box(-1,shelf?28:24));main.addView(detail,box(-1,shelf?20:17));
            }else{
                art=cover(main,side,side>42?144:96);labels(main,title,detail);
                LinearLayout commands=row();commands.setPadding(dp(10),0,dp(6),0);
                if(coverControls==null)commands.setBackgroundColor(theme.bg);
                if(action==RowAction.OPEN)actions=add(commands,"Open",()->{});
                else{
                    actions=squareAction(commands,"•••",()->{});
                    actions.setContentDescription("Actions");
                }
                container.addView(commands,box(-2,-1));
            }
            container.addView(main,0,flex(-1));
        }
    }
    private final class QueueRows extends RecyclerView.Adapter<QueueHolder>{
        private List<Entry> visible=new ArrayList<>();
        private String displayedMove="";
        void refresh(){
            List<Entry> before=visible,after=shownEntries();
            boolean canReverse=after.size()>=3&&moving.isEmpty(); // Current song plus at least two upcoming.
            if(!canReverse&&reverseButton.hasFocus())focusTarget(repeatButton);
            reverseButton.setEnabled(canReverse);
            if(moving.isEmpty())textChanged(queueHint,after.isEmpty()?"Your queue is empty. Find music in Search.":"Current and upcoming tracks");
            // Preserve the focused holder through edits and repeated player snapshots.
            // Queue entry IDs distinguish multiple copies of the same recording.
            boolean moveChanged=!displayedMove.equals(moving);
            DiffUtil.DiffResult changes=DiffUtil.calculateDiff(new DiffUtil.Callback(){
                public int getOldListSize(){return before.size();}
                public int getNewListSize(){return after.size();}
                public boolean areItemsTheSame(int a,int b){return before.get(a).id.equals(after.get(b).id);}
                public boolean areContentsTheSame(int a,int b){
                    Entry old=before.get(a),next=after.get(b);
                    return !moveChanged&&a==b&&old.current==next.current
                            &&(a==0||before.get(a-1).current==after.get(b-1).current)
                            &&(a==before.size()-1)==(b==after.size()-1)
                            &&old.track.title.equals(next.track.title)&&old.track.artist.equals(next.track.artist)
                            &&old.track.thumbnailUrl.equals(next.track.thumbnailUrl);
                }
            });
            // A removed row loses its focus target. Put Undo one press away,
            // then return to the restored song instead of leaving the queue.
            int restored=RecyclerView.NO_POSITION;
            if(screen==Screen.QUEUE&&undoButton.isEnabled()){
                if(queueList.hasFocus()&&after.size()<before.size()){
                    View child=queueList.getFocusedChild();
                    int at=child==null?RecyclerView.NO_POSITION:queueList.getChildAdapterPosition(child);
                    if(at>=0&&at<before.size()&&changes.convertOldPositionToNew(at)==RecyclerView.NO_POSITION)
                        focusTarget(undoButton);
                }else if(undoButton.hasFocus()&&after.size()>before.size()){
                    for(int i=0;i<after.size();i++)if(changes.convertNewPositionToOld(i)==RecyclerView.NO_POSITION){
                        restored=i;break;
                    }
                }
            }
            visible=after;displayedMove=moving;
            changes.dispatchUpdatesTo(this);
            if(restored!=RecyclerView.NO_POSITION)focusRow(queueList,restored,false,0);
        }
        @Override public QueueHolder onCreateViewHolder(ViewGroup parent,int type){return new QueueHolder();}
        @Override public void onBindViewHolder(QueueHolder holder,int position){
            Entry entry=visible.get(position);
            holder.art.load(entry.track.thumbnailUrl);
            holder.title.setText(entry.track.title);
            String state=entry.current?"Now playing":moving.equals(entry.id)?"Moving":"";
            holder.detail.setText(state+(state.isEmpty()||entry.track.artist.isEmpty()?"":" · ")+entry.track.artist);
            holder.main.setSelected(entry.current||moving.equals(entry.id));
            holder.main.setOnClickListener(v->{if(moving.isEmpty())playEntry(entry.id);else commitMove();});
            holder.actions.setOnClickListener(v->queueActions(entry));
            boolean editable=!entry.current&&moving.isEmpty();
            holder.up.setVisibility(editable&&position>0&&!visible.get(position-1).current?View.VISIBLE:View.GONE);
            holder.down.setVisibility(editable&&position+1<visible.size()?View.VISIBLE:View.GONE);
            holder.remove.setVisibility(editable?View.VISIBLE:View.GONE);
            holder.up.setOnClickListener(v->shift(entry,-1));holder.down.setOnClickListener(v->shift(entry,1));
            holder.remove.setOnClickListener(v->removeEntry(entry));
        }
        private void shift(Entry entry,int delta){
            if(!moving.isEmpty())return;
            Bundle args=entry.shiftArgs(visible,delta);
            if(args!=null)send(NativePlaybackCommands.MOVE,args,"Queue updated.");
        }
        @Override public int getItemCount(){return visible.size();}
    }
    private void removeEntry(Entry entry){
        send(NativePlaybackCommands.REMOVE,NativePlaybackCommands.entryArgs(entry.id),"Removed · Undo is available in Queue.");
    }
    private final class QueueHolder extends TrackHolder{
        final Button up,down,remove;
        QueueHolder(){
            super(false,42,RowAction.QUEUE);
            LinearLayout commands=(LinearLayout)actions.getParent();
            up=squareAction(commands,"↑",()->{});up.setContentDescription("Move up");
            down=squareAction(commands,"↓",()->{});down.setContentDescription("Move down");
            NativeUi.size(up,16);NativeUi.size(down,16);
            remove=add(commands,"Remove",()->{});
        }
    }
}
