package dev.ytmusictv.nativeapp.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import dev.ytmusictv.R;
import dev.ytmusictv.nativeapp.remote.*;
import dev.ytmusictv.nativeapp.remote.Phones.Phone;
import java.util.concurrent.CompletableFuture;

final class PhonePanel implements RemoteHost.Listener {
    private final Activity tv;
    private final Button header;
    private RemoteHost host;
    private AlertDialog panel,confirmation;
    private TextView address,description,devices;
    private ImageView qr;
    private Button link,done;
    private LinearLayout rows;
    private String rendered="";
    private final Handler main=new Handler(Looper.getMainLooper());

    PhonePanel(Activity tv,Button header){this.tv=tv;this.header=header;}
    private int dp(int n){return NativeUi.dp(tv,n);}
    private LinearLayout box(boolean horizontal){
        LinearLayout v=new LinearLayout(tv);
        v.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setBaselineAligned(false);return v;
    }
    private void add(LinearLayout parent,View view,int width,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width<0?-1:dp(width),dp(height),width==0?1:0);
        if(parent.getChildCount()>0&&parent.getOrientation()==LinearLayout.HORIZONTAL)p.setMarginStart(dp(8));
        parent.addView(view,p);
    }
    private TextView label(LinearLayout parent,String text,int size,int height){
        TextView v=NativeUi.text(tv,text,size,NativeUi.theme(tv).ink);add(parent,v,-1,height);return v;
    }
    private Button action(LinearLayout row,String text,int width,Runnable callback){
        Button b=NativeUi.button(tv,text,callback);b.setPadding(dp(6),0,dp(6),0);
        add(row,b,width,NativeUi.ACTION_HEIGHT);return b;
    }
    private AlertDialog show(LinearLayout content,int width){
        AlertDialog dialog=new AlertDialog.Builder(tv,R.style.AppDialogTheme).setView(content).create();
        dialog.show();Window w=dialog.getWindow();
        if(w!=null){w.setDimAmount(.82f);w.setLayout(dp(width),-2);}
        return dialog;
    }
    void open(){
        if(panel!=null||tv.isFinishing())return;
        boolean starting=host==null;
        if(starting)host=new RemoteHost(tv,this);
        host.panel(true);
        LinearLayout page=box(false);
        page.setPadding(dp(24),dp(16),dp(24),dp(20));
        NativeUi.heading(label(page,"Connect phone  ·  "+android.os.Build.MODEL,22,36));
        description=label(page,"Starting phone control…",12,40);description.setTextColor(NativeUi.theme(tv).muted);
        LinearLayout body=box(true);
        qr=new ImageView(tv);qr.setContentDescription("Scan to open Music for TV");add(body,qr,194,194);
        LinearLayout right=box(false);right.setPadding(dp(14),0,0,0);
        devices=label(right,"",14,28);NativeUi.heading(devices);
        rows=box(false);rows.setGravity(Gravity.TOP);add(right,rows,-1,176);
        add(body,right,0,206);add(page,body,-1,210);
        address=label(page,"",15,34);NativeUi.heading(address);
        link=NativeUi.button(tv,"",()->{if(host.linked())host.unlink();else host.link();});
        add(page,link,-1,36);link.setVisibility(View.GONE);
        LinearLayout controls=box(true);
        done=action(controls,"Done",100,()->panel.dismiss());
        action(controls,"Disconnect all",138,()->host.clear());
        action(controls,"Turn off phone control",178,this::close);
        add(page,controls,-1,50);
        panel=show(page,680);
        panel.setOnDismissListener(d->{if(panel==d){panel=null;if(host!=null)host.panel(false);}});
        rendered="";done.requestFocus();
        if(starting)host.start();else refresh();
    }
    @Override public void refresh(){
        if(host==null)return;
        int approved=0;
        for(Phone p:host.devices())if(p.allowed())approved++;
        headerLabel(approved==0?"Connect phone":"Phones · "+approved);
        if(panel==null)return;
        String origin=host.origin();
        if(!origin.isEmpty()&&!origin.equals(rendered)){
            rendered=origin;
            address.setText(origin);
            description.setText("Scan or type this address on the same home network. Match the code before approving.\n"+
                    (origin.startsWith("http:")?"Use trusted Wi-Fi only. Local control is unencrypted.":"Private access requires a separate YouTube Music grant."));
            try{
                BitMatrix bits=new QRCodeWriter().encode(origin,BarcodeFormat.QR_CODE,dp(194),dp(194));
                int w=bits.getWidth(),h=bits.getHeight();int[] pixels=new int[w*h];
                for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=bits.get(x,y)?0xff080709:0xffffffff;
                qr.setImageBitmap(Bitmap.createBitmap(pixels,w,h,Bitmap.Config.RGB_565));
            }catch(Exception ignored){qr.setContentDescription("Use the address below");}
        }
        link.setVisibility(host.configured()?View.VISIBLE:View.GONE);
        link.setText(host.linked()?"Disconnect YouTube Music · "+host.accountLabel():host.accountLabel());
        devices.setText("Phones   "+approved+" / 4");
        boolean reset=rows.hasFocus();
        rows.removeAllViews();
        if(host.devices().isEmpty()){
            TextView tip=label(rows,"Waiting for a request…\n\nIf the page won’t open, check local network access on your phone and avoid isolated guest Wi-Fi.",13,146);
            tip.setTextColor(NativeUi.theme(tv).muted);
        }
        for(Phone phone:host.devices()){
            LinearLayout row=box(true);
            // A long device name must never wrap over the approval code.
            LinearLayout identity=box(false);
            label(identity,phone.name,12,20).setSingleLine();
            label(identity,phone.allowed()?access(phone):"Code  "+phone.code,12,20).setSingleLine();
            add(row,identity,0,42);
            if(phone.allowed()){
                action(row,"Access",80,()->permissions(phone));
                action(row,"Remove",80,()->host.remove(phone));
            }else{
                action(row,"Deny",80,()->host.remove(phone));
                action(row,"Allow",80,()->host.allow(phone));
            }
            add(rows,row,-1,44);
        }
        if(reset)done.requestFocus();
    }
    void revokePlaybackLogs(){
        if(host!=null)host.revokePlaybackLogs();
    }
    private String access(Phone p){
        return "Queue"+((p.rights()&Phones.LOGS)!=0?" · Logs":"")+((p.rights()&Phones.LOCAL)!=0?" · TV lists":"")
                +((p.rights()&Phones.EDIT)!=0?" · Edit account":(p.rights()&Phones.VIEW)!=0?" · View account":"");
    }
    private void permissions(Phone phone){
        LinearLayout content=box(false);
        content.setPadding(dp(20),dp(16),dp(20),dp(18));
        NativeUi.heading(label(content,phone.name,18,34));
        TextView note=label(content,"All phones see the shared queue. TV playlists are shared with phones that have access. "+
                (host.linked()?"Each account edit needs TV approval.":"Account access needs HTTPS and a linked YouTube account."),12,64);
        note.setTextColor(NativeUi.theme(tv).muted);
        int[] flags={Phones.LOCAL,Phones.LOGS,Phones.VIEW,Phones.EDIT};
        String[] labels={"Manage TV playlists",host.logsEnabled()?"View playback logs":"Playback logs off in Preferences",
                "View account playlists","Edit account playlists"};
        Button[] buttons=new Button[flags.length];
        Runnable update=()->{
            for(int i=0;i<flags.length;i++){
                boolean enabled=(phone.rights()&flags[i])!=0;
                String status=flags[i]==Phones.LOGS&&!buttons[i].isEnabled()?"":enabled?"  ·  On":"  ·  Off";
                buttons[i].setText(labels[i]+status);
            }
        };
        for(int i=0;i<flags.length;i++){
            final int flag=flags[i];
            buttons[i]=action(content,"",-1,()->{
                int mask=phone.rights()^flag;
                if(flag==Phones.VIEW&&(mask&Phones.VIEW)==0)mask&=~Phones.EDIT;
                if(host!=null)host.grant(phone,mask);
                update.run();
            });
            buttons[i].setEnabled(flag==Phones.LOGS?host.logsEnabled():flag==Phones.LOCAL||host.linked());
        }
        update.run();
        Button close=action(content,"Done",-1,()->{});
        AlertDialog dialog=show(content,426);
        close.setOnClickListener(v->dialog.dismiss());
        buttons[0].requestFocus();
        dialog.setOnDismissListener(d->permissionsDialog=null);
        permissionsDialog=dialog;
    }
    private AlertDialog permissionsDialog;
    @Override public void confirm(String summary,CompletableFuture<Boolean> decision){
        if(host==null||confirmation!=null||tv.isFinishing()){decision.complete(false);return;}
        LinearLayout content=box(false);content.setPadding(dp(22),dp(18),dp(22),dp(18));
        NativeUi.heading(label(content,"Change YouTube Music?",18,36));
        label(content,summary,14,144);
        LinearLayout actions=box(true);
        Button deny=action(actions,"Deny",112,()->confirmation.dismiss());
        action(actions,"Confirm",130,()->{decision.complete(true);confirmation.dismiss();});
        add(content,actions,-1,42);
        AlertDialog dialog=show(content,470);confirmation=dialog;
        dialog.setOnDismissListener(d->{decision.complete(false);confirmation=null;});
        main.postDelayed(()->{if(confirmation==dialog)dialog.dismiss();},59000);
        deny.requestFocus();
    }
    public void stopped(String reason){
        close();Toast.makeText(tv,reason,Toast.LENGTH_LONG).show();
    }
    void close(){
        main.removeCallbacksAndMessages(null);
        if(permissionsDialog!=null)permissionsDialog.dismiss();
        if(confirmation!=null)confirmation.dismiss();
        if(panel!=null){panel.dismiss();panel=null;}
        if(host!=null){host.close();host=null;}
        headerLabel("Connect phone");
    }
    private void headerLabel(String label){
        if(header.length()==0)header.setContentDescription(label);
        else header.setText(label);
    }
}
