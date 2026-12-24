package app.biliberry;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import net.rim.device.api.ui.Graphics;

/** Decode the actual login panel's draw calls. Only synthetic URLs are used. */
public final class QRTest {
    public static void main(String[] args)throws Exception{
        String value=AccountTest.ticket().url;
        for(int i=0;i<21;i++){
            if(i>=3)value=AccountTest.ticket().url.replace(AccountTest.key,String.format("%032d",i-2));
            LoginPanel panel=new LoginPanel(new LoginScreen(new BiliBerry()));
            panel.pixels=LoginCode.encode(value);
            final Graphics canvas=new Graphics();
            panel.paint(canvas);
            LuminanceSource source=new LuminanceSource(640,480){
                public byte[] getMatrix(){return canvas.pixels;}
                public byte[] getRow(int n,byte[] row){
                    if(row==null || row.length<640)row=new byte[640];
                    System.arraycopy(canvas.pixels,n*640,row,0,640);
                    return row;
                }
            };
            Result result=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)));
            if(!value.equals(result.getText()))throw new AssertionError();
            value+="&padding="+AccountTest.key;
        }
        System.out.println("PASS / 21 QR round trips at 640x480 with desktop ZXing");
    }
}
