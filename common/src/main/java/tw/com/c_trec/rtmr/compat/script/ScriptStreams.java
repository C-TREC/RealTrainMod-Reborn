package tw.com.c_trec.rtmr.compat.script;

import javax.script.ScriptContext;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.Reader;

/**
 * The standard streams of the pack script engines. Every engine, script context and Nashorn context makes its own
 * writers for System.out / System.err and a reader for System.in, each with about 24 KB of buffers; with thousands of
 * pack scripts that is hundreds of megabytes for streams that write to the same place. All of them use the ones here
 * instead (PrintWriter and InputStreamReader lock themselves, so several threads may use one).
 */
public final class ScriptStreams {
    private ScriptStreams() {
    }

    /** made at the first use: System.out / System.err are the game's log streams by then */
    private static final class Holder {
        static final OutputStream OUT_STREAM = System.out, ERR_STREAM = System.err;
        static final InputStream IN_STREAM = System.in;
        static final PrintWriter OUT = new PrintWriter(OUT_STREAM, true);
        static final PrintWriter ERR = new PrintWriter(ERR_STREAM, true);
        static final Reader IN = new InputStreamReader(IN_STREAM);
    }

    /** gives the context the writer, error writer and reader a new SimpleScriptContext has */
    public static void share(ScriptContext context) {
        context.setWriter(autoFlushWriter(System.out));
        context.setErrorWriter(autoFlushWriter(System.err));
        context.setReader(System.in == Holder.IN_STREAM ? Holder.IN : new InputStreamReader(System.in));
    }

    /** what {@code new PrintWriter(stream, true)} is; one writer for all callers when the stream is a standard one */
    public static PrintWriter autoFlushWriter(OutputStream stream) {
        if (stream == Holder.OUT_STREAM) return Holder.OUT;
        if (stream == Holder.ERR_STREAM) return Holder.ERR;
        return new PrintWriter(stream, true);
    }
}
