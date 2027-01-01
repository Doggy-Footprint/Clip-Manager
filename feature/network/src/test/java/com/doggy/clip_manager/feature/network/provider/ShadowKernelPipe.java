package com.doggy.clip_manager.feature.network.provider;

import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.IOException;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowParcelFileDescriptor;

@Implements(ParcelFileDescriptor.class)
public class ShadowKernelPipe extends ShadowParcelFileDescriptor {
    @Implementation
    protected static ParcelFileDescriptor[] createReliablePipe() throws IOException {
        File fifo = RuntimeEnvironment.getTempDirectory().create("kernel-pipe").resolve("pipe").toFile();
        makeFifo(fifo);
        ParcelFileDescriptor writeEnd = ParcelFileDescriptor.open(fifo, ParcelFileDescriptor.MODE_READ_WRITE);
        ParcelFileDescriptor readEnd = ParcelFileDescriptor.open(fifo, ParcelFileDescriptor.MODE_READ_ONLY);
        return new ParcelFileDescriptor[] {readEnd, writeEnd};
    }

    private static void makeFifo(File fifo) throws IOException {
        try {
            int exit = new ProcessBuilder("mkfifo", fifo.getPath()).start().waitFor();
            if (exit != 0) throw new IOException("mkfifo ended with " + exit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("mkfifo was interrupted", e);
        }
    }
}
