package app.biliberry;

import bbl21.bc.crypto.modes.AEADBlockCipher;
import bbl21.bc.crypto.tls.DefaultTlsCipherFactory;
import bbl21.bc.media.crypto.modes.GCMBlockCipher;
import bbl21.bc.media.crypto.modes.gcm.Tables64kGCMMultiplier;

/** Only the allowlisted MP4 hosts use the larger provider tables.
 * Each direction gets a fresh instance, never shared across connections. */
final class MediaCiphers extends DefaultTlsCipherFactory {
    static DefaultTlsCipherFactory forHost(String host){
        return MediaUrl.allowed(host)?new MediaCiphers():new DefaultTlsCipherFactory();
    }
    protected AEADBlockCipher createAEADBlockCipher_AES_GCM(){
        return new GCMBlockCipher(createAESEngine(),new Tables64kGCMMultiplier());
    }
}
