package io.github.sombra335.pocketagy;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputContentInfo;
import android.webkit.WebView;

/**
 * Rich-content WebView subclass that advertises image MIME types to Android soft keyboards
 * (Samsung Keyboard, Gboard, SwiftKey) via EditorInfo.contentMimeTypes and intercepts
 * InputConnection.commitContent() so tapping screenshots, images, or GIFs in the Android
 * keyboard clipboard tray pastes them directly into the Antigravity workspace composer.
 */
public class PocketWebView extends WebView {

    public interface OnCommitImageListener {
        void onCommitImage(Uri uri, String mimeType, InputContentInfo info);
    }

    private static final String[] IMAGE_MIMES = new String[] {
        "image/png", "image/jpeg", "image/webp", "image/gif", "image/*"
    };

    private OnCommitImageListener commitImageListener;

    public PocketWebView(Context context) {
        super(context);
    }

    public void setOnCommitImageListener(OnCommitImageListener listener) {
        this.commitImageListener = listener;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        InputConnection ic = super.onCreateInputConnection(outAttrs);
        if (ic == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && outAttrs != null) {
            outAttrs.contentMimeTypes = IMAGE_MIMES;
            return new InputConnectionWrapper(ic, false) {
                @Override
                public boolean commitContent(InputContentInfo inputContentInfo, int flags, Bundle opts) {
                    if (inputContentInfo != null && commitImageListener != null) {
                        if ((flags & InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0) {
                            try {
                                inputContentInfo.requestPermission();
                            } catch (Exception e) {
                                return false;
                            }
                        }
                        Uri uri = inputContentInfo.getContentUri();
                        String mime = "image/png";
                        if (inputContentInfo.getDescription() != null
                                && inputContentInfo.getDescription().getMimeTypeCount() > 0) {
                            String m = inputContentInfo.getDescription().getMimeType(0);
                            if (m != null && !m.isEmpty()) mime = m;
                        }
                        if (uri != null) {
                            commitImageListener.onCommitImage(uri, mime, inputContentInfo);
                            return true;
                        }
                    }
                    return super.commitContent(inputContentInfo, flags, opts);
                }
            };
        }
        return ic;
    }
}
