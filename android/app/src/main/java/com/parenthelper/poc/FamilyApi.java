package com.parenthelper.poc;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import okhttp3.*;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Private per-installation credential, never included in a notification. */
final class FamilyApi {
    private static final MediaType JSON=MediaType.get("application/json; charset=utf-8");
    private static final OkHttpClient HTTP=new OkHttpClient.Builder()
        .callTimeout(75,TimeUnit.SECONDS).connectTimeout(25,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("family_device",Context.MODE_PRIVATE);}
    static String credential(Context c){return prefs(c).getString("credential","");}
    static String role(Context c){return prefs(c).getString("role","");}
    static JSONObject obj(String... pairs) throws Exception {
        JSONObject out=new JSONObject();
        for(int i=0;i<pairs.length;i+=2)out.put(pairs[i],pairs[i+1]);
        return out;
    }
    static JSONObject call(Context c,String path,JSONObject body) throws Exception {
        Request.Builder b=new Request.Builder().url(SessionClient.HTTPS+"/family"+path);
        String key=credential(c);
        if(!key.isEmpty())b.header("Authorization","Bearer "+key);
        if(body!=null)b.post(RequestBody.create(body.toString(),JSON));
        try(Response r=HTTP.newCall(b.build()).execute()){
            if(r.body()==null)throw new IOException("No server response.");
            String raw=r.body().string();JSONObject data;
            try{data=new JSONObject(raw);}catch(Exception e){throw new IOException("Family service unavailable. Try again.");}
            if(!r.isSuccessful()){
                Object detail=data.opt("detail");
                String message=detail instanceof String?(String)detail:"Family service unavailable.";
                if(r.code()==404 && path.equals("/register"))message="V2 relay is not configured yet.";
                throw new IOException(message);
            }
            return data;
        }
    }
    static void register(Context c,String name,String role) throws Exception{
        JSONObject result=call(c,"/register",obj("name",name,"role",role));
        String issued=result.getString("credential");
        if(!issued.matches("[0-9a-f]{48}\\.[0-9a-f]{64}"))throw new IOException("Invalid device registration.");
        prefs(c).edit().putString("credential",issued).putString("role",result.getString("role"))
            .putString("name",result.getString("name")).remove("registered_push").apply();
    }
    /** True when the server was told. force: send even if this phone believes it already did. */
    static boolean updatePush(Context c,String token,boolean force) throws Exception{
        if(!role(c).equals("parent")||credential(c).isEmpty())return false;
        if(!force&&token.equals(prefs(c).getString("registered_push","")))return false;
        call(c,"/push",obj("push",token));
        prefs(c).edit().putString("registered_push",token).apply();
        return true;
    }
}
