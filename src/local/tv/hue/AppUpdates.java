package local.tv.hue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;

final class AppUpdates {
    private static final int LIMIT = 64 * 1024 * 1024;
    private static boolean busy;

    static String label(Context activity, String key) {
        String[] values;
        switch (key) {
            case "beta": values = new String[]{"Zahrnout také beta verze", "Include beta versions", "Auch Betaversionen berücksichtigen", "Inclure les versions bêta", "Incluir versiones beta", "Uwzględnij wersje beta"}; break;
            case "installed": values = new String[]{"Nainstalovaná verze", "Installed version", "Installierte Version", "Version installée", "Versión instalada", "Zainstalowana wersja"}; break;
            case "only": values = new String[]{"Pouze aktualizace aplikace Legacy", "Legacy updates only", "Nur Updates für Legacy", "Mises à jour Legacy uniquement", "Solo actualizaciones de Legacy", "Tylko aktualizacje Legacy"}; break;
            case "current": values = new String[]{"Pro zvolený typ aktualizací není dostupná novější verze Legacy.", "No newer Legacy version is available with these settings.", "Mit dieser Auswahl ist keine neuere Legacy-Version verfügbar.", "Aucune version Legacy plus récente avec ces réglages.", "No hay una versión Legacy más reciente con esta selección.", "Brak nowszej wersji Legacy dla tych ustawień."}; break;
            case "checking": values = new String[]{"Kontroluji aktualizace Legacy na GitHubu…", "Checking GitHub for Legacy updates…", "Suche auf GitHub nach Legacy-Updates …", "Recherche de mises à jour Legacy sur GitHub…", "Buscando actualizaciones de Legacy en GitHub…", "Sprawdzanie aktualizacji Legacy w GitHub…"}; break;
            case "check": values = new String[]{"Zkontrolovat aktualizace", "Check for updates", "Nach Updates suchen", "Rechercher des mises à jour", "Buscar actualizaciones", "Sprawdź aktualizacje"}; break;
            case "available": values = new String[]{"Je dostupná verze %s. Chcete ji stáhnout a nainstalovat? Vaše nastavení zůstane uložené.", "Version %s is available. Download and install it? Your settings will be preserved.", "Version %s ist verfügbar. Möchten Sie sie herunterladen und installieren? Ihre Einstellungen bleiben erhalten.", "La version %s est disponible. Voulez-vous la télécharger et l’installer ? Vos réglages seront conservés.", "La versión %s está disponible. ¿Quieres descargarla e instalarla? Se conservarán tus ajustes.", "Dostępna jest wersja %s. Pobrać i zainstalować? Twoje ustawienia zostaną zachowane."}; break;
            case "install": values = new String[]{"Stáhnout a aktualizovat", "Download and update", "Herunterladen und aktualisieren", "Télécharger et mettre à jour", "Descargar y actualizar", "Pobierz i zaktualizuj"}; break;
            case "permission": values = new String[]{"Povolte této aplikaci instalaci z neznámého zdroje a potom znovu zkontrolujte aktualizace.", "Allow this app to install from this source, then check for updates again.", "Erlauben Sie Installationen aus dieser Quelle und suchen Sie erneut nach Updates.", "Autorisez l’installation depuis cette source, puis recherchez à nouveau les mises à jour.", "Permite instalar desde esta fuente y vuelve a buscar actualizaciones.", "Zezwól na instalowanie z tego źródła i ponownie sprawdź aktualizacje."}; break;
            case "downloading": values = new String[]{"Stahuji a ověřuji aktualizaci…", "Downloading and verifying the update…", "Das Update wird heruntergeladen und geprüft …", "Téléchargement et vérification de la mise à jour…", "Descargando y verificando la actualización…", "Pobieranie i weryfikowanie aktualizacji…"}; break;
            default: values = new String[]{"Aktualizaci se nepodařilo ověřit nebo zahájit.", "Could not verify or start the update.", "Das Update konnte nicht geprüft oder gestartet werden.", "Impossible de vérifier ou de lancer la mise à jour.", "No se pudo verificar o iniciar la actualización.", "Nie udało się zweryfikować ani rozpocząć aktualizacji."};
        }
        switch (activity.getResources().getConfiguration().getLocales().get(0).getLanguage()) {
            case "cs": return values[0];
            case "de": return values[2];
            case "fr": return values[3];
            case "es": return values[4];
            case "pl": return values[5];
            default: return values[1];
        }
    }

    private static long code(PackageInfo info) {
        return android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    static void check(Activity activity) {
        android.content.SharedPreferences prefs = activity.getSharedPreferences("legacy_updates", 0);
        android.widget.CheckBox beta = new android.widget.CheckBox(activity);
        int dp = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        android.widget.FrameLayout row = new android.widget.FrameLayout(activity);
        row.setPadding(dp,dp/2,dp,dp/2);
        row.addView(beta, new android.widget.FrameLayout.LayoutParams(-1,-2));
        beta.setText(label(activity, "beta"));
        beta.setTextColor(android.graphics.Color.WHITE);
        beta.setOnFocusChangeListener((v,focused) -> v.setBackgroundColor(focused
                ? android.graphics.Color.rgb(40,105,170) : android.graphics.Color.rgb(48,55,68)));
        beta.setChecked(prefs.getBoolean("beta", false));
        beta.setOnCheckedChangeListener((v, checked) -> prefs.edit().putBoolean("beta", checked).apply());
        String installed;
        try { installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { message(activity,"error"); return; }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(label(activity, "check"))
                .setMessage(label(activity, "installed")+" · "+installed+"\n"+label(activity, "only"))
                .setView(row)
                .setNegativeButton(Strings.get(activity, "back"), null)
                .setPositiveButton(label(activity, "check"), (d,w) -> lookup(activity,beta.isChecked()))
                .show();
        beta.requestFocus();
    }

    private static void lookup(Activity activity, boolean beta) {
        run(activity, "checking", () -> {
            PackageInfo installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            ByteArrayOutputStream index = new ByteArrayOutputStream();
            fetch(LegacyUpdates.BASE+"updates.properties", index, 16384);
            LegacyUpdates item = LegacyUpdates.select(new ByteArrayInputStream(index.toByteArray()),beta,code(installed));
            Diagnostics.event("update","update.checked","installed="+code(installed)+" beta="+beta
                    +" candidate="+(item==null?"none":item.code));
            if(item==null&&!beta){
                LegacyUpdates stable=LegacyUpdates.select(new ByteArrayInputStream(index.toByteArray()),false,0);
                if(stable!=null&&stable.code<code(installed))return () -> new AlertDialog.Builder(activity)
                    .setMessage(String.format(SetupStrings.get(activity,"stable_old"),stable.version))
                    .setPositiveButton(android.R.string.ok,null).show();
            }
            if (item==null) return () -> message(activity,"current");
            String name=item.version+("beta".equals(item.channel)?" (beta)":"");
            return () -> new AlertDialog.Builder(activity)
                    .setMessage(String.format(label(activity, "available"), name)+"\n\n"+SetupStrings.get(activity,"reopen"))
                    .setNegativeButton(Strings.get(activity, "cancel"), null)
                    .setPositiveButton(label(activity, "install"), (d,w) -> install(activity,item))
                    .show();
        });
    }

    private static void install(Activity activity, LegacyUpdates item) {
        PackageManager manager = activity.getPackageManager();
        if (!manager.canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity).setMessage(label(activity, "permission"))
                    .setNegativeButton(Strings.get(activity, "cancel"), null)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        try {
                            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName())));
                        } catch (RuntimeException unavailable) {
                            message(activity, "error");
                        }
                    }).show();
            return;
        }
        run(activity, "downloading", () -> {
            File apk = File.createTempFile("hue-update-", ".apk", activity.getCacheDir());
            try {
                try (OutputStream output = new FileOutputStream(apk)) { fetch(item.url(), output, LIMIT); }
                item.verify(apk);
                boolean modern = android.os.Build.VERSION.SDK_INT >= 28;
                int flags = modern ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
                PackageInfo installed = manager.getPackageInfo(activity.getPackageName(), flags);
                PackageInfo candidate = manager.getPackageArchiveInfo(apk.getPath(), flags);
                if (candidate == null || !installed.packageName.equals(candidate.packageName)
                        || !item.matches(candidate.versionName,code(candidate),code(installed))
                        || !(modern ? Arrays.equals(candidate.signingInfo.getApkContentsSigners(),
                                installed.signingInfo.getApkContentsSigners())
                                : candidate.signatures!=null && candidate.signatures.length>0 &&
                                  Arrays.equals(candidate.signatures,installed.signatures))) {
                    throw new IOException("APK identity, signature or version mismatch");
                }
                Diagnostics.event("update","update.verified","versionCode="+item.code);
                submit(activity, apk);
            } finally {
                apk.delete();
            }
            return () -> {};
        });
    }

    private static void submit(Activity activity, File apk) throws IOException {
        PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(activity.getPackageName());
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        }
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream input = new FileInputStream(apk);
                    OutputStream output = session.openWrite("base.apk", 0, apk.length())) {
                transfer(input, output, LIMIT);
                session.fsync(output);
            }
            Intent callback = new Intent(activity, UpdateInstallReceiver.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (android.os.Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            session.commit(PendingIntent.getBroadcast(activity, id, callback, flags).getIntentSender());
        } catch (IOException | RuntimeException error) {
            installer.abandonSession(id);
            throw error;
        }
    }

    private static void fetch(String address, OutputStream output, long limit) throws IOException {
        URL url = new URL(address);
        for (int redirects = 0; redirects < 5; redirects++) {
            if (!"https".equals(url.getProtocol()) || !"raw.githubusercontent.com".equals(url.getHost())
                    || !url.toString().startsWith(LegacyUpdates.BASE)) {
                throw new IOException("Unexpected GitHub host");
            }
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setUseCaches(false);
            connection.setRequestProperty("Cache-Control","no-cache");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "Ambilight-Hue-Android-TV");
            try {
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("Missing redirect");
                    url = new URL(url, location);
                    continue;
                }
                if (code != 200) {
                    Diagnostics.event("update","update.http.error","status="+code);
                    throw new IOException("GitHub HTTP " + code);
                }
                try (InputStream input = connection.getInputStream()) { transfer(input, output, limit); }
                return;
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    private static void transfer(InputStream input, OutputStream output, long limit) throws IOException {
        byte[] buffer = new byte[32768];
        int read;
        while ((read = input.read(buffer)) != -1) {
            limit -= read;
            if (limit < 0) throw new IOException("Response too large");
            output.write(buffer, 0, read);
        }
    }

    private interface Work { Runnable execute() throws Exception; }

    private static void run(Activity activity, String stage, Work work) {
        if (busy) return;
        busy = true;
        AlertDialog progress = new AlertDialog.Builder(activity).setMessage(label(activity, stage))
                .setCancelable(false).show();
        new Thread(() -> {
            Runnable result;
            try { result = work.execute(); }
            catch (Exception error) {
                Diagnostics.error("update", "update."+stage+".error", error);
                result = () -> message(activity, "error");
            }
            Runnable show = result;
            activity.runOnUiThread(() -> {
                busy = false;
                progress.dismiss();
                if (activity.isFinishing() || activity.isDestroyed()) return;
                show.run();
            });
        }, "app-update").start();
    }

    private static void message(Activity activity, String code) {
        new AlertDialog.Builder(activity).setMessage(label(activity, code))
                .setPositiveButton(android.R.string.ok, null).show();
    }
}
