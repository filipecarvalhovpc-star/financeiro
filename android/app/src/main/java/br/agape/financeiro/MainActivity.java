package br.agape.financeiro;

import android.Manifest;
import android.app.KeyguardManager;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

/**
 * Financeiro Ágape: abre a plataforma (GitHub Pages) numa tela própria e entrega à página
 * a biometria do aparelho, a mesma que desbloqueia o tablet (rosto ou digital, inclusive o
 * reconhecimento facial "simples"), com o PIN do aparelho como reserva.
 *
 * Aparelho confiável: se o tablet tem bloqueio de tela (rosto, digital, PIN ou padrão), quem
 * está com ele desbloqueado já provou ser o dono. Então o app entra direto, sem pedir de novo.
 * Sem bloqueio de tela no aparelho, a página pede a senha do app.
 */
public class MainActivity extends AppCompatActivity {
    private static final String APP_URL = "https://filipecarvalhovpc-star.github.io/financeiro/";
    private static final String APP_HOST = "filipecarvalhovpc-star.github.io";
    private static final int AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    private WebView web;
    private ValueCallback<Uri[]> arquivoCallback;
    private PermissionRequest pedidoMic;
    private ActivityResultLauncher<Intent> escolherArquivo;
    private ActivityResultLauncher<String> pedirMic;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(s.getUserAgentString() + " AgapeNativo/1");

        web.addJavascriptInterface(new Ponte(), "AgapeNative");

        escolherArquivo = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            if (arquivoCallback == null) return;
            Uri[] res = WebChromeClient.FileChooserParams.parseResult(r.getResultCode(), r.getData());
            arquivoCallback.onReceiveValue(res);
            arquivoCallback = null;
        });
        pedirMic = registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
            if (pedidoMic == null) return;
            if (ok) pedidoMic.grant(pedidoMic.getResources()); else pedidoMic.deny();
            pedidoMic = null;
        });

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (APP_HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith("/financeiro")) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true; // links de fora (WhatsApp, Claude, Drive) abrem no app próprio
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (arquivoCallback != null) arquivoCallback.onReceiveValue(null);
                arquivoCallback = cb;
                try { escolherArquivo.launch(p.createIntent()); } catch (Exception e) { arquivoCallback = null; return false; }
                return true;
            }
            @Override
            public void onPermissionRequest(PermissionRequest req) {
                runOnUiThread(() -> {
                    for (String r : req.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                            if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                req.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                            } else { pedidoMic = req; pedirMic.launch(Manifest.permission.RECORD_AUDIO); }
                            return;
                        }
                    }
                    req.deny();
                });
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (web.canGoBack()) web.goBack(); else { setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); }
            }
        });

        if (savedInstanceState != null) web.restoreState(savedInstanceState); else web.loadUrl(APP_URL);
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }

    /** Ponte com a página: só a página do Financeiro é carregada nesta tela (os outros endereços abrem fora). */
    private class Ponte {
        @JavascriptInterface
        public boolean disponivel() {
            return aparelhoProtegido() || BiometricManager.from(MainActivity.this).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS;
        }

        @JavascriptInterface
        public boolean confiavel() { return aparelhoProtegido(); }

        @JavascriptInterface
        public void autenticar() {
            if (aparelhoProtegido()) { responder(true); return; } // o desbloqueio do tablet já confirmou o dono
            runOnUiThread(() -> {
                BiometricPrompt bp = new BiometricPrompt(MainActivity.this, ContextCompat.getMainExecutor(MainActivity.this),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult r) { responder(true); }
                            @Override public void onAuthenticationError(int code, @NonNull CharSequence msg) { responder(false); }
                        });
                BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Financeiro Ágape")
                        .setSubtitle("Entrar com o rosto ou a digital do aparelho")
                        .setAllowedAuthenticators(AUTH)
                        .build();
                try { bp.authenticate(info); } catch (Exception e) { responder(false); }
            });
        }

        @JavascriptInterface
        public void imprimir(String titulo) {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                String nome = (titulo == null || titulo.isEmpty()) ? "Financeiro Ágape" : titulo;
                PrintDocumentAdapter ad = web.createPrintDocumentAdapter(nome);
                pm.print(nome, ad, new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
            });
        }
    }

    private boolean aparelhoProtegido() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure() && !km.isKeyguardLocked();
    }

    private void responder(boolean ok) {
        web.post(() -> web.evaluateJavascript("window.__agapeBio&&window.__agapeBio(" + ok + ")", null));
    }
}
