package com.parenthelper.poc;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.ArrayList;
import java.util.Locale;

public final class MainActivity extends Activity {
    static volatile SessionClient current;
    enum Agreed { NOTHING, LOOK, TAP }
    static final class FamilyJoin {
        final boolean parent; final String code,key,other;
        /** What the family member just agreed to on the approval screen, for this session only. */
        final Agreed agreed;
        FamilyJoin(boolean parent,String code,String key,String other,Agreed agreed){this.parent=parent;this.code=code;this.key=key;this.other=other;this.agreed=agreed;}
    }
    static volatile FamilyJoin handoff;
    private boolean familySession;
    private Button familyHome,languageButton,renew;
    private LinearLayout config;
    private boolean redirected;
    private final int INK=Color.rgb(28,49,44), MUTED=Color.rgb(86,112,102),
        GREEN=Color.rgb(25,105,82), BG=Color.rgb(240,245,243), WHITE=Color.WHITE;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private RadioGroup roles;
    private RadioButton parent,helper;
    private EditText codeInput;
    private TextView status,detail,invite,photoCount,photoInfo,screenInfo,connectionLabel;
    private Button connect,approve,copy,stop,sharePhotos,screenStart,screenStop,prev,next,save,share,clear;
    private LinearLayout waitingCard, parentCard, helperCard, screenCard, photosCard;
    private ImageView screenView,photoView;
    private final ArrayList<byte[]> photos=new ArrayList<>();
    private int selectedPhoto=0;
    private long generation;
    private boolean sending, screenRequest;
    private boolean wantControl,askedConsent,openedRemote;
    private Agreed agreed=Agreed.NOTHING;
    private String other="";
    private RemoteScreenDialog remote;
    private Dialog consent;
    private Button setup,fullScreen;
    private TextView screenTitle;
    private byte[] saveBytes;
    private String message="Choose how you want to use ParentHelper.";
    private final Runnable ticker=new Runnable() {
        @Override public void run() { refresh();ui.postDelayed(this,500); }
    };
    private String t(String value,Object... args){return Language.text(this,value,args);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private void add(LinearLayout p,View v,int top){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.topMargin=dp(top);p.addView(v,l);}
    private LinearLayout panel(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(18),dp(18),dp(18),dp(18));l.setBackground(bg(WHITE,20));return l;}
    private Button button(String title,int color,int fg){Button b=new Button(this);b.setText(title);b.setTextColor(fg);b.setAllCaps(false);b.setTextSize(17);b.setMinHeight(dp(60));b.setBackground(bg(color,16));return b;}
    private Button primary(String title){return button(title,GREEN,WHITE);}
    private Button secondary(String title){return button(title,Color.rgb(222,233,228),INK);}
    private boolean isParent(){return parent.isChecked();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void visible(View v,boolean yes){v.setVisibility(yes?View.VISIBLE:View.GONE);}
    private ImageView imageView(int height){ImageView v=new ImageView(this);v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setBackground(bg(BG,12));v.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(height)));return v;}
    private void addImage(LinearLayout parent,ImageView image,int height){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(height));lp.topMargin=dp(10);parent.addView(image,lp);}
    private void cleanupShareCache(){
        File dir=new File(getCacheDir(),"shared_photos");File[] files=dir.listFiles();
        if(files!=null) for(File f:files) if(System.currentTimeMillis()-f.lastModified()>24*60*60*1000L) f.delete();
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        if(!Language.selected(this)&&handoff==null&&(current==null||!current.active())){
            redirected=true;startActivity(new Intent(this,LanguageActivity.class));finish();return;
        }
        FamilyJoin join=handoff;handoff=null;
        if(join==null&&!getIntent().getBooleanExtra("legacy",false)&&FamilyActivity.configured(this)){
            redirected=true;
            startActivity(new Intent(this,FamilyActivity.class));
            finish();return;
        }
        ScreenShareService.channel(this);
        cleanupShareCache();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(22),dp(20),dp(28));scroll.addView(root);
        setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35) scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        add(root,BrandHeader.create(this,INK,MUTED),0);
        languageButton=secondary(t("Language • భాష"));
        add(root,languageButton,4);
        languageButton.setOnClickListener(v->{
            if((current==null||!current.active())&&photos.isEmpty()&&!sending)
                Language.choose(this,this::recreate);
        });
        LinearLayout live=panel();
        status=text(t("Ready"),23,GREEN,true);detail=text(t(message),16,MUTED,false);
        add(live,status,0);add(live,detail,6);
        connectionLabel=text("",13,MUTED,false);add(live,connectionLabel,5);
        add(root,live,18);
        stop=button("✕  "+t("End help session"),Color.rgb(161,54,44),WHITE);add(root,stop,10);
        renew=primary("✓  "+t("Allow another 60 minutes"));add(root,renew,8);
        renew.setOnClickListener(v->{
            SessionClient s=current;
            if(s!=null&&s.canRenew())new AlertDialog.Builder(this)
                .setTitle(t("Continue help for another 60 minutes?"))
                .setMessage(t("Only continue if you still want help. You or your helper can stop at any time."))
                .setNegativeButton(t("Cancel"),null)
                .setPositiveButton(t("Allow"), (d,w)->{if(current==s&&s.renew()){message=t("Renewing help session…");refresh();}}).show();
        });

        familyHome=secondary(t("My family devices"));
        add(root,familyHome,10);
        familyHome.setOnClickListener(v->{if(current==null||!current.active()){
            startActivity(new Intent(this,FamilyActivity.class));finish();
        }});
        config=panel();add(config,text(t("What would you like to do?"),17,INK,true),0);
        roles=new RadioGroup(this);roles.setOrientation(RadioGroup.VERTICAL);
        parent=new RadioButton(this);parent.setId(View.generateViewId());parent.setText(t("I need help"));parent.setTextSize(19);parent.setMinHeight(dp(48));parent.setTextColor(INK);
        helper=new RadioButton(this);helper.setId(View.generateViewId());helper.setText(t("I'm helping someone"));helper.setTextSize(19);helper.setMinHeight(dp(48));helper.setTextColor(INK);
        roles.addView(parent);roles.addView(helper);roles.check(parent.getId());
        add(config,roles,8);
        codeInput=new EditText(this);codeInput.setSingleLine(true);codeInput.setTextSize(20);
        codeInput.setHint(t("Enter help code"));codeInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        codeInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16),new InputFilter.AllCaps()});
        codeInput.setSaveEnabled(false);codeInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        codeInput.setPadding(dp(12),dp(12),dp(12),dp(12));codeInput.setBackground(bg(BG,10));
        add(config,codeInput,10);
        connect=primary(t("Get help code"));add(config,connect,10);
        add(root,config,12);

        waitingCard=panel();
        add(waitingCard,text(t("Your private help code"),17,INK,true),0);
        invite=text("",26,GREEN,true);invite.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);invite.setGravity(Gravity.CENTER);
        add(waitingCard,invite,12);
        add(waitingCard,text(t("Give this code only to the person you trust. It expires in 5 minutes."),15,MUTED,false),8);
        copy=secondary(t("Copy help code"));add(waitingCard,copy,8);
        approve=primary(t("Allow help for up to 60 minutes"));add(waitingCard,approve,10);
        add(root,waitingCard,12);

        parentCard=panel();
        add(parentCard,text(t("You are in control"),20,GREEN,true),0);
        add(parentCard,text(t("Your helper sees and taps only what you allow. Press the red ✕ to stop."),15,MUTED,false),6);
        sharePhotos=primary("📷  "+t("Choose and send photos"));sharePhotos.setMinHeight(dp(76));sharePhotos.setTextSize(20);add(parentCard,sharePhotos,14);
        screenStart=primary("▣  "+t("Share my screen"));screenStart.setMinHeight(dp(76));screenStart.setTextSize(20);add(parentCard,screenStart,8);
        screenStop=button("■  "+t("Stop screen sharing"),Color.rgb(175,48,51),WHITE);screenStop.setMinHeight(dp(76));add(parentCard,screenStop,6);
        setup=secondary(t("Set up tap help"));add(parentCard,setup,8);
        setup.setOnClickListener(v->ControlSetup.open(this));
        photoInfo=text("",14,MUTED,false);add(parentCard,photoInfo,8);
        add(root,parentCard,12);

        helperCard=panel();add(helperCard,text(t("Your approved help session"),20,GREEN,true),0);
        add(helperCard,text(t("Ask your parent to choose photos or start screen sharing. You can view and save what they send."),15,MUTED,false),6);
        add(root,helperCard,12);

        screenCard=panel();screenTitle=text(t("Live screen • view only"),17,INK,true);add(screenCard,screenTitle,0);
        screenInfo=text(t("Waiting for screen sharing to start."),14,MUTED,false);add(screenCard,screenInfo,5);
        fullScreen=primary("⛶  "+t("Open full screen"));add(screenCard,fullScreen,8);
        fullScreen.setOnClickListener(v->openRemote());
        screenView=imageView(420);addImage(screenCard,screenView,420);
        add(root,screenCard,12);

        photosCard=panel();add(photosCard,text(t("Photos shared with you"),19,INK,true),0);
        photoCount=text(t("No photos yet"),14,MUTED,false);add(photosCard,photoCount,6);
        photoView=imageView(250);addImage(photosCard,photoView,250);
        LinearLayout nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);
        prev=secondary(t("Previous"));next=secondary(t("Next"));
        nav.addView(prev,new LinearLayout.LayoutParams(0,-2,1));nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(photosCard,nav,6);
        save=primary(t("Save photo"));share=secondary(t("Share via WhatsApp or other apps"));clear=secondary(t("Clear received photos"));
        add(photosCard,save,8);add(photosCard,share,5);add(photosCard,clear,5);
        add(root,photosCard,12);

        add(root,text(t("Help works only during a session you allow. Sharing and tap help stop when the screen locks or the session ends."),13,MUTED,false),12);

        roles.setOnCheckedChangeListener((group,id)->{message=t("Choose a new help session.");refresh();});
        connect.setOnClickListener(v->begin());
        copy.setOnClickListener(v->{
            SessionClient s=current;
            if(s!=null && !s.code.isEmpty()) {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(t("ParentHelper help code"),s.code));
                toast(t("Help code copied. Share it privately."));
            }
        });
        approve.setOnClickListener(v->{
            SessionClient s=current;
            if(s==null || !s.candidate) return;
            new AlertDialog.Builder(this).setTitle(t("Allow your helper?"))
                .setMessage(t("Only approve if you know the person who entered your code. The session lasts up to 60 minutes with both updated apps. Nothing is shared until you choose it."))
                .setNegativeButton(t("Cancel"),null)
                .setPositiveButton(t("Allow"), (d,w)->{if(current==s && s.approve()){message=t("Approving help session…");refresh();}else toast(t("Session is no longer available."));}).show();
        });
        sharePhotos.setOnClickListener(v->choosePhotos());
        screenStart.setOnClickListener(v->startScreen());
        screenStop.setOnClickListener(v->stopService(new Intent(this,ScreenShareService.class)));
        stop.setOnClickListener(v->end(t("You ended the help session.")));
        prev.setOnClickListener(v->{if(selectedPhoto>0){selectedPhoto--;showPhoto();}});
        next.setOnClickListener(v->{if(selectedPhoto+1<photos.size()){selectedPhoto++;showPhoto();}});
        save.setOnClickListener(v->savePhoto());
        share.setOnClickListener(v->sharePhoto());
        clear.setOnClickListener(v->{photos.clear();selectedPhoto=0;showPhoto();refresh();});
        refresh();
        if(join!=null){
            roles.check(join.parent?parent.getId():helper.getId());
            familySession=true;other=join.other;
            beginSession(join.parent,"",join);
        }
    }

    private boolean sessionOwn(SessionClient s){return s!=null && s==current && s.parent && s.active() && s.approved;}
    private void begin(){
        if(current!=null && current.active()) return;
        final boolean role=isParent();
        String supplied=codeInput.getText().toString().replace(" ","").replace("-","").toUpperCase(Locale.US);
        if(!role && !supplied.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}")) {toast(t("Enter the 12-character help code."));return;}
        familySession=false;other="";
        beginSession(role,supplied,null);
    }
    private void beginSession(boolean role,String supplied,FamilyJoin join){
        photos.clear();selectedPhoto=0;showPhoto();
        askedConsent=false;openedRemote=false;
        agreed=join==null?Agreed.NOTHING:join.agreed;
        screenView.setImageDrawable(null);photoInfo.setText("");
        message=t("Connecting to ParentHelper. The free relay may take a moment to wake.");
        final long g=++generation;
        SessionClient s=new SessionClient(role,new SessionClient.Events() {
            @Override public void state(String m){ui.post(()->{if(g!=generation)return;message=m;refresh();});}
            @Override public void image(int type,byte[] bytes){
                if(type==SessionClient.SCREEN){
                    Bitmap bmp=Images.preview(bytes);
                    if(bmp!=null)ui.post(()->{
                        SessionClient c=current;
                        if(g==generation && c!=null && c.approved && c.screen) {
                            screenView.setImageBitmap(bmp);
                            if(!openedRemote){openedRemote=true;openRemote();}
                            if(remote!=null)remote.frame(bmp);
                        }
                        else bmp.recycle();
                    });
                } else if(type==SessionClient.PHOTO){
                    ui.post(()->{
                        if(g!=generation || current==null || !current.approved)return;
                        if(photos.size()>=8)photos.remove(0);
                        photos.add(bytes);selectedPhoto=photos.size()-1;showPhoto();refresh();
                    });
                }
            }
            @Override public void ended(String m){ui.post(()->{
                if(g!=generation)return;
                current=null;screenRequest=false;sending=false;
                stopService(new Intent(MainActivity.this,ScreenShareService.class));
                screenView.setImageDrawable(null);message=m;refresh();
            });}
        });
        current=s;
        codeInput.setText("");
        if(join==null)s.connect(supplied);else s.connectIssued(join.code,join.key);
        refresh();
    }
    private void end(String reason){
        ++generation;
        SessionClient s=current;current=null;screenRequest=false;sending=false;
        if(s!=null)s.stop();
        stopService(new Intent(this,ScreenShareService.class));
        screenView.setImageDrawable(null);message=reason;refresh();
    }
    private void choosePhotos(){
        if(!sessionOwn(current) || sending)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        try{startActivityForResult(i,40);}catch(RuntimeException e){toast(t("No photo picker is available."));}
    }
    private void sendSelected(ArrayList<Uri> uris,SessionClient s){
        if(!sessionOwn(s)||sending)return;
        final long g=generation;
        sending=true;photoInfo.setText(t("Sending selected photos…"));refresh();
        new Thread(()->{
            int sent=0;
            for(Uri uri:uris){
                if(!sessionOwn(s))break;
                try{byte[] data=Images.selectedPhoto(getApplicationContext(),uri);
                    if(s.sendImage(SessionClient.PHOTO,data)){sent++;Thread.sleep(500);} else break;
                }catch(Exception e){break;}
            }
            final int total=sent;
            ui.post(()->{
                if(g!=generation)return;
                sending=false;
                photoInfo.setText(total==uris.size()? t("Queued %d selected photo(s). Ask your helper to confirm receipt.",total):
                    t("Queued %d of %d. Try again if needed.",total,uris.size()));
                refresh();
            });
        },"ParentHelperPhotoSend").start();
    }
    private void startScreen(){
        if(!sessionOwn(current)||screenRequest||ScreenShareService.running)return;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},5);return;
        }
        if(!ScreenShareService.notificationsAvailable(this)){notificationSettings();return;}
        // Already answered on the approval screen: use that answer once. Sharing again later asks again.
        Agreed answer=agreed;agreed=Agreed.NOTHING;
        if(answer==Agreed.NOTHING)askConsent();
        else requestCapture(current,answer==Agreed.TAP&&current.controlSupported&&RemoteControlService.ready());
    }
    /** Android shows the permission question only once or twice; after that only Settings can turn it on. */
    private void notificationSettings(){
        toast(t("Enable ParentHelper notifications before screen sharing."));
        try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}
        catch(RuntimeException ignored){/* The message above says what to do. */}
    }
    /** The parent's one decision, as two big buttons. Android's own screen-sharing prompt still follows. */
    private void askConsent(){
        SessionClient s=current;
        if(!sessionOwn(s)||(consent!=null&&consent.isShowing()))return;
        boolean tap=s.controlSupported&&RemoteControlService.ready();
        LinearLayout box=panel();box.setPadding(dp(22),dp(22),dp(22),dp(22));
        TextView heart=text("♡",54,GREEN,true);heart.setGravity(Gravity.CENTER);add(box,heart,0);
        if(!other.isEmpty()){TextView name=text(other,30,INK,true);name.setGravity(Gravity.CENTER);add(box,name,0);}
        TextView ask=text(t(tap?"Let them see and tap this phone?":"Let them see this phone?"),23,INK,true);
        ask.setGravity(Gravity.CENTER);add(box,ask,6);
        TextView note=text(t(tap?"They will see your screen and can tap, scroll and type. Press the red ✕ at any time to stop.":
            "They will see your screen but cannot touch it. You can stop at any time."),16,MUTED,false);
        note.setGravity(Gravity.CENTER);add(box,note,10);
        Dialog d=new Dialog(this);consent=d;d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Button yes=button("✓  "+t("Allow"),GREEN,WHITE);yes.setTextSize(26);yes.setMinHeight(dp(92));add(box,yes,20);
        yes.setOnClickListener(v->{d.dismiss();requestCapture(s,tap);});
        Button no=button("✕  "+t("Decline"),Color.rgb(175,48,51),WHITE);no.setTextSize(26);no.setMinHeight(dp(92));add(box,no,12);
        no.setOnClickListener(v->d.dismiss());
        if(tap){Button look=secondary(t("Only let them look"));add(box,look,12);look.setOnClickListener(v->{d.dismiss();requestCapture(s,false);});}
        ScrollView scroll=new ScrollView(this);scroll.addView(box);d.setContentView(scroll);
        if(d.getWindow()!=null){d.getWindow().setBackgroundDrawable(bg(WHITE,24));d.getWindow().setLayout(-1,-2);}
        d.show();
    }
    private void requestCapture(SessionClient s,boolean control){
        if(!sessionOwn(s)||screenRequest||ScreenShareService.running)return;
        try {
            MediaProjectionManager mgr=getSystemService(MediaProjectionManager.class);
            // Android 14+ can share a single app; taps need the whole screen to line up.
            Intent ask=Build.VERSION.SDK_INT>=34?
                mgr.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay()):
                mgr.createScreenCaptureIntent();
            screenRequest=true;wantControl=control;
            startActivityForResult(ask,41);
            refresh();
        }catch(RuntimeException e){screenRequest=false;toast(t("Screen sharing is unavailable."));}
    }
    @Override public void onRequestPermissionsResult(int req,String[] names,int[] results){
        super.onRequestPermissionsResult(req,names,results);
        if(req!=5||results.length==0)return;
        if(results[0]==PackageManager.PERMISSION_GRANTED)startScreen();else notificationSettings();
    }
    private void openRemote(){
        if(isFinishing()||current==null||current.parent||!current.screen)return;
        if(remote==null)remote=new RemoteScreenDialog(this,new RemoteScreenDialog.Actions(){
            @Override public void send(RemoteInput input){SessionClient s=current;if(s!=null)s.sendInput(input);}
            @Override public void end(){MainActivity.this.end(t("You ended the help session."));}
        });
        android.graphics.drawable.Drawable now=screenView.getDrawable();
        if(now instanceof android.graphics.drawable.BitmapDrawable)
            remote.frame(((android.graphics.drawable.BitmapDrawable)now).getBitmap());
        remote.show();refresh();
    }

    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==40 && result==RESULT_OK && data!=null){
            SessionClient s=current;if(!sessionOwn(s))return;
            ArrayList<Uri> uris=new ArrayList<>();
            ClipData clip=data.getClipData();
            if(clip!=null)for(int j=0;j<Math.min(8,clip.getItemCount());j++){Uri u=clip.getItemAt(j).getUri();if(u!=null)uris.add(u);}
            else if(data.getData()!=null) uris.add(data.getData());
            if(!uris.isEmpty())new AlertDialog.Builder(this).setTitle(t("Send selected photos?"))
                .setMessage(t("Send %d selected photo(s) to the helper in this approved session.",uris.size()))
                .setNegativeButton(t("Cancel"),null).setPositiveButton(t("Send"),(d,w)->sendSelected(uris,s)).show();
        }else if(req==41){
            screenRequest=false;
            if(result==RESULT_OK && data!=null && sessionOwn(current)){
                try{startForegroundService(new Intent(this,ScreenShareService.class).putExtra("projection",data).putExtra("control",wantControl));}
                catch(RuntimeException e){toast(t("Could not start screen sharing. Try again."));}
            }
            refresh();
        }else if(req==42){
            byte[] bytes=saveBytes;saveBytes=null;
            if(result==RESULT_OK && data!=null && data.getData()!=null && bytes!=null){
                try(OutputStream out=getContentResolver().openOutputStream(data.getData())){
                    if(out==null)throw new IOException();out.write(bytes);toast(t("Photo saved."));
                }catch(Exception e){toast(t("Could not save photo."));}
            }
        }
    }

    private void showPhoto(){
        if(photos.isEmpty()){
            photoView.setImageDrawable(null);photoCount.setText(t("No photos yet"));return;
        }
        selectedPhoto=Math.max(0,Math.min(selectedPhoto,photos.size()-1));
        byte[] data=photos.get(selectedPhoto);Bitmap bmp=Images.preview(data);
        photoView.setImageBitmap(bmp);photoCount.setText(t("Photo %d of %d",selectedPhoto+1,photos.size()));
    }
    private void savePhoto(){
        if(photos.isEmpty())return;
        saveBytes=photos.get(selectedPhoto);
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/jpeg")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"ParentHelper-photo-"+System.currentTimeMillis()+".jpg");
        try{startActivityForResult(i,42);}catch(RuntimeException e){saveBytes=null;toast(t("No photo-saving app available."));}
    }
    private void sharePhoto(){
        if(photos.isEmpty())return;
        try{
            File dir=new File(getCacheDir(),"shared_photos");if(!dir.exists()&&!dir.mkdirs())throw new IOException();
            File file=new File(dir,"photo-"+System.currentTimeMillis()+".jpg");
            try(FileOutputStream out=new FileOutputStream(file)){out.write(photos.get(selectedPhoto));}
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".files",file);
            Intent i=new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM,uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newUri(getContentResolver(),t("Shared photo"),uri));
            startActivity(Intent.createChooser(i,t("Share received photo")));
        }catch(Exception e){toast(t("Could not share photo."));}
    }
    private void refresh(){
        SessionClient s=current;
        boolean busy=s!=null && s.active();
        boolean approved=busy && s.approved;
        boolean par=busy?s.parent:isParent();
        boolean waiting=busy&&par&&!approved&&s.waiting;
        status.setText(approved?t("Help connected"):busy?(waiting?t("Waiting for helper"):t("Connecting")):t("Ready"));
        detail.setText(t(message));
        long seconds=approved?s.remainingSeconds():0;
        connectionLabel.setText(approved?t("%s remaining • end anytime",String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)):"");
        visible(renew,approved&&par&&s.renewable&&(s.canRenew()||s.renewPending));
        renew.setEnabled(approved&&s.canRenew());
        visible(connectionLabel,approved);
        parent.setEnabled(!busy);helper.setEnabled(!busy);connect.setEnabled(!busy);
        connect.setText(par?t("Get help code"):t("Join help session"));
        visible(codeInput,!par&&!busy);
        visible(connect,!busy);
        visible(familyHome,!busy);
        visible(languageButton,!busy&&photos.isEmpty()&&!sending);
        visible(config,!familySession);
        visible(waitingCard,waiting&&!familySession);
        if(waiting) invite.setText(s.code.length()==12?s.code.substring(0,4)+" "+s.code.substring(4,8)+" "+s.code.substring(8):s.code);
        visible(approve,waiting&&s.candidate);
        visible(parentCard,approved&&par);
        sharePhotos.setEnabled(!sending);
        visible(screenStart,approved&&par&&!ScreenShareService.running);
        screenStart.setEnabled(!screenRequest);
        visible(screenStop,approved&&par&&ScreenShareService.running);
        visible(setup,approved&&par&&!ScreenShareService.running&&!RemoteControlService.ready());
        // After approval, go straight to the one question that matters.
        if(approved&&par&&s.controlSupported&&!askedConsent&&!sending){askedConsent=true;startScreen();}
        if(!(approved&&par)&&consent!=null){consent.dismiss();consent=null;}
        visible(helperCard,approved&&!par);
        boolean view=approved&&!par&&s.screen;
        visible(screenCard,view);
        if(view){
            screenTitle.setText(t(s.control?"Live screen • you can tap":"Live screen • view only"));
            visible(screenInfo,screenView.getDrawable()==null);
            if(remote!=null)remote.update(s.control,s.guard);
        }else{
            screenView.setImageDrawable(null);openedRemote=false;
            if(remote!=null){remote.dismiss();remote=null;}
        }
        visible(photosCard,!par&&(approved||!photos.isEmpty()));
        boolean has=!photos.isEmpty();
        visible(photoView,has);visible(prev,has);visible(next,has);visible(save,has);visible(share,has);visible(clear,has);
        prev.setEnabled(has&&selectedPhoto>0);next.setEnabled(has&&selectedPhoto+1<photos.size());
        visible(stop,busy);
    }
    @Override protected void onResume(){super.onResume();if(!redirected){ui.removeCallbacks(ticker);ui.post(ticker);}}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if((intent.hasExtra("help_request")||intent.hasExtra("pairing_request"))&&(current==null||!current.active())){
            redirected=true;
            startActivity(new Intent(this,FamilyActivity.class));finish();
        }
    }
    @Override protected void onPause(){ui.removeCallbacks(ticker);super.onPause();}
    @Override protected void onDestroy(){
        if(!redirected){
            SessionClient s=current;current=null;++generation;if(s!=null)s.stop();
            stopService(new Intent(this,ScreenShareService.class));
        }
        if(consent!=null)consent.dismiss();
        if(remote!=null)remote.dismiss();
        ui.removeCallbacks(ticker);super.onDestroy();
    }
}
