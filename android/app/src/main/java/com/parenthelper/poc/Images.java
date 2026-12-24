package com.parenthelper.poc;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;

final class Images {
    private Images() {}
    static byte[] selectedPhoto(Context context,Uri uri) throws IOException {
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=context.getContentResolver().openInputStream(uri)) {
            if(in==null) throw new IOException();
            BitmapFactory.decodeStream(in,null,opts);
        }
        if(opts.outWidth<=0 || opts.outHeight<=0) throw new IOException("Unsupported image");
        int sample=1;
        while(Math.max(opts.outWidth,opts.outHeight)/sample>1800 && sample<1024) sample*=2;
        opts.inJustDecodeBounds=false;opts.inSampleSize=sample;
        Bitmap bitmap;
        try(InputStream in=context.getContentResolver().openInputStream(uri)) {
            if(in==null) throw new IOException();
            bitmap=BitmapFactory.decodeStream(in,null,opts);
        }
        if(bitmap==null) throw new IOException();
        try {
            for(int q:new int[]{85,70,50,30}) {
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG,q,out);
                if(out.size()<=SessionClient.MAX_IMAGE) return out.toByteArray();
            }
            throw new IOException("Image too large");
        } finally { bitmap.recycle(); }
    }
    static Bitmap preview(byte[] jpeg) {
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);
        if(opts.outWidth<=0 || opts.outHeight<=0 || opts.outWidth>4096 || opts.outHeight>4096) return null;
        opts.inJustDecodeBounds=false;
        opts.inSampleSize=Math.max(1,Math.max(opts.outWidth,opts.outHeight)/1400);
        return BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);
    }
}
