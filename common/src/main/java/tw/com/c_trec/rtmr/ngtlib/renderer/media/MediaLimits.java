package tw.com.c_trec.rtmr.ngtlib.renderer.media;

import jp.ngt.ngtlib.renderer.media.AnimatedPicture;
import jp.ngt.ngtlib.renderer.media.GIF;
import jp.ngt.ngtlib.renderer.media.Picture;

import jp.ngt.ngtlib.io.NGTLog;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.util.Iterator;

/**
 * byte size and pixel size limits for the images
 * the media monitors load from a URL (Picture, and the http GIFs of AnimatedPicture / EBB), and a decode check, so a
 * huge or non-image response is rejected instead of exhausting memory or crashing the client (1.12: ImageIO.read null
 * -> NPE). Nothing else of the 1.12 loading is changed (same URL schemes, synchronous on the render thread, no
 * timeouts, network errors retried the same way). The limits are set from config/rtm.cfg (RTMConfig, "Media").
 */
public final class MediaLimits {
    /** maximum bytes read from one URL (rtm.cfg Media/maxDownloadKB, default 4096 KB) */
    public static volatile long maxBytes = 4096L * 1024L;
    /** maximum width and height in pixels of one image / GIF frame (rtm.cfg Media/maxImageSize, default 4096) */
    public static volatile int maxImageSize = 4096;

    private MediaLimits() {
    }

    /** the response is not accepted (too large, not an image, cannot be decoded); not retried */
    public static final class RejectedException extends Exception {
        public RejectedException(String msg) {
            super(msg);
        }
    }

    /**
     * Reads the URL as the 1.12 code did (URL#openConnection + getInputStream, no timeouts) but at most
     * {@link #maxBytes}. IOExceptions (404, refused connection, ...) are thrown as in 1.12.
     */
    public static byte[] readLimited(URL url) throws IOException, RejectedException {
        long max = maxBytes;
        URLConnection conn = url.openConnection();
        long length = conn.getContentLengthLong();
        if (length > max) {
            close(conn);
            throw new RejectedException("too large: " + length + " bytes (limit " + max + ")");
        }
        try (InputStream in = conn.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(length > 0 ? (int) length : 8192);
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > max) {
                    close(conn);
                    throw new RejectedException("too large: more than " + max + " bytes");
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void close(URLConnection conn) {
        if (conn instanceof HttpURLConnection http) {
            http.disconnect();
        } else {
            try {
                conn.getInputStream().close();
            } catch (IOException ignored) {
                // the fetch is rejected either way; closing only frees the connection sooner
            }
        }
    }

    /** rejects a width / height outside 1..{@link #maxImageSize} */
    public static void checkSize(int width, int height) throws RejectedException {
        int max = maxImageSize;
        if (width <= 0 || height <= 0 || width > max || height > max) {
            throw new RejectedException("image size " + width + "x" + height + " (limit " + max + "x" + max + ")");
        }
    }

    /**
     * Decodes the first image like ImageIO#read (first reader for the data, seekForwardOnly / ignoreMetadata, default
     * read param), after checking its size from the header. Data no reader accepts, an image outside the size limit and
     * any decode error are rejected.
     */
    public static BufferedImage decode(byte[] data) throws RejectedException {
        ImageReader reader = null;
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> it = iis == null ? null : ImageIO.getImageReaders(iis);
            if (it == null || !it.hasNext()) {
                throw new RejectedException("not an image (" + data.length + " bytes)");
            }
            reader = it.next();
            reader.setInput(iis, true, true);
            checkSize(reader.getWidth(0), reader.getHeight(0));
            BufferedImage image = reader.read(0, reader.getDefaultReadParam());
            if (image == null) {
                throw new RejectedException("no image decoded");
            }
            return image;
        } catch (IOException | RuntimeException e) {
            throw new RejectedException("cannot decode: " + e);
        } finally {
            if (reader != null) {
                reader.dispose();
            }
        }
    }

    public static void logRejected(String url, RejectedException e) {
        NGTLog.logger.warn("[media] {} rejected: {}", url, e.getMessage());
    }
}
