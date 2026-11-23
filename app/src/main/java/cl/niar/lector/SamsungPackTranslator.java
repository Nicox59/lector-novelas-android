package cl.niar.lector;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import java.io.FileOutputStream;
import dalvik.system.DexClassLoader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class SamsungPackTranslator implements AutoCloseable {
    static final String ID = "samsung-local";
    static final String MODEL = "samsung-enzh";
    private static final String PACKAGE = "com.samsung.android.nmt.apps.t2t.languagepack.enzh";
    private static final String SAMSUNG_CERT = "34df0e7a9f1cf1892e45c056b4973cd81ccf148a4050d11aea4ac5a65f900a42";
    private static final String ASSETS = "assets/enzh/";
    private static final String ENGINE = "com.samsung.sr.nmt.t2t.translator.engine.";
    private static final int PARAGRAPH_TOKEN_LIMIT = 96;
    private static String loadedApk;
    private static ClassLoader engineLoader;
    private final Object model, vocab;
    private final Method encode, decode, translate, freeModel, freeVocab;
    private final int eos, maxInput, maxOutput;

    SamsungPackTranslator(Context context) throws Exception {
        if (Build.VERSION.SDK_INT < 28 || !android.os.Process.is64Bit()
                || !Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("arm64-v8a")) {
            throw new IllegalStateException("Samsung local requiere un Galaxy compatible de 64 bits.");
        }
        PackageManager packages = context.getPackageManager();
        byte[] certificate = new byte[SAMSUNG_CERT.length() / 2];
        for (int i = 0; i < certificate.length; i++) {
            certificate[i] = (byte) Integer.parseInt(SAMSUNG_CERT.substring(i * 2, i * 2 + 2), 16);
        }
        PackageInfo pack;
        try {
            pack = packages.getPackageInfo(PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException missing) {
            throw new IllegalStateException("Descarga Chino simplificado en Ajustes → Administración general → Paquetes de idioma de Samsung.", missing);
        }
        if (!packages.hasSigningCertificate(PACKAGE, certificate, PackageManager.CERT_INPUT_SHA256)) {
            throw new IllegalStateException("La firma del paquete chino–inglés de Samsung es incompatible.");
        }
        String apk = pack.applicationInfo.sourceDir;
        File directory = new File(context.getCodeCacheDir(), "samsung-zh-en-" + pack.getLongVersionCode());
        Files.createDirectories(directory.toPath());
        File weights, settings, vocabFile;
        Properties config = new Properties();
        try (ZipFile zip = new ZipFile(apk)) {
            try (InputStream stream = zip.getInputStream(required(zip, ASSETS + "configs/zh2en.yaml"))) {
                config.load(new java.io.InputStreamReader(stream, StandardCharsets.UTF_8));
            }
            if (!"SrCpp".equals(config.getProperty("engineType")) || !"fairseq".equals(config.getProperty("modelType"))) {
                throw new IOException("Unsupported Samsung model format");
            }
            weights = extract(zip, ASSETS + config.getProperty("modelPath"), directory);
            settings = extract(zip, ASSETS + config.getProperty("hParamsPath"), directory);
            vocabFile = extract(zip, ASSETS + config.getProperty("sourceVocabPath"), directory);
            for (String library : new String[]{"libcpp_infer_lib.so", "libjsoncpp.so", "libsentencepiece_lib.so",
                    "libsentencepiece.so", "libtransformer.so"}) {
                extract(zip, "lib/arm64-v8a/" + library, directory);
            }
        }
        eos = Integer.parseInt(config.getProperty("eosId"));
        maxInput = Integer.parseInt(config.getProperty("maxInputLength"));
        maxOutput = Integer.parseInt(config.getProperty("maxOutputLength"));
        ClassLoader loader = engineLoader(context, apk, directory);
        Class<?> modelClass = loader.loadClass(ENGINE + "model.SrCppModelJni");
        Class<?> vocabClass = loader.loadClass(ENGINE + "vocab.sentencepiece.SentencePieceVocabJni");
        model = modelClass.getConstructor().newInstance();
        vocab = vocabClass.getConstructor().newInstance();
        Method loadModel = modelClass.getMethod("c", int.class, long.class, long.class,
                int.class, long.class, long.class, int.class, int.class, String.class);
        Method loadVocab = vocabClass.getMethod("e", int.class, long.class, long.class);
        encode = vocabClass.getMethod("c", String.class);
        decode = vocabClass.getMethod("b", int[].class);
        translate = modelClass.getMethod("d", int.class, int.class, int.class, int[].class);
        freeModel = modelClass.getMethod("a");
        freeVocab = vocabClass.getMethod("a");
        try (ParcelFileDescriptor weightsFd = open(weights);
             ParcelFileDescriptor settingsFd = open(settings);
             ParcelFileDescriptor vocabFd = open(vocabFile)) {
            loadModel.invoke(model, weightsFd.getFd(), 0L, weights.length(), settingsFd.getFd(),
                    0L, settings.length(), maxInput, maxOutput, "fairseq");
            loadVocab.invoke(vocab, vocabFd.getFd(), 0L, vocabFile.length());
        } catch (Exception error) {
            close();
            throw error;
        }
    }

    String translate(String source) throws Exception {
        List<String> paragraphs = new ArrayList<>();
        for (String paragraph : source.split("\\R+")) {
            if (!paragraph.trim().isEmpty()) paragraphs.add(translateParagraph(paragraph.trim()));
        }
        if (paragraphs.isEmpty()) throw new IllegalArgumentException("El capítulo está vacío.");
        return String.join("\n\n", paragraphs);
    }

    private String translateParagraph(String paragraph) throws Exception {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
        int[] tokens = (int[]) encode.invoke(vocab, paragraph);
        if (tokens.length < Math.min(maxInput, PARAGRAPH_TOKEN_LIMIT)) {
            int[] input = Arrays.copyOf(tokens, tokens.length + 1);
            input[tokens.length] = eos;
            int[] output = (int[]) translate.invoke(model, eos, 1, 4, input);
            if (output.length > 0 && output.length < maxOutput) {
                String result = (String) decode.invoke(vocab, (Object) output);
                if (!result.trim().isEmpty()) return result;
            }
        }
        BreakIterator sentences = BreakIterator.getSentenceInstance(Locale.SIMPLIFIED_CHINESE);
        sentences.setText(paragraph);
        if (sentences.next() < paragraph.length()) {
            List<String> translated = new ArrayList<>();
            for (int start = sentences.first(), end = sentences.next(); end != BreakIterator.DONE;
                    start = end, end = sentences.next()) {
                String sentence = paragraph.substring(start, end).trim();
                if (!sentence.isEmpty()) translated.add(translateParagraph(sentence));
            }
            return String.join(" ", translated);
        }
        int middle = paragraph.offsetByCodePoints(0, paragraph.codePointCount(0, paragraph.length()) / 2);
        if (middle == 0) throw new IllegalStateException("Samsung devolvió un fragmento vacío o incompleto.");
        return translateParagraph(paragraph.substring(0, middle).trim()) + " "
                + translateParagraph(paragraph.substring(middle).trim());
    }

    @Override public void close() {
        release(freeModel, model);
        release(freeVocab, vocab);
    }

    private static void release(Method method, Object handle) {
        try {
            method.invoke(handle);
        } catch (ReflectiveOperationException | LinkageError error) {
            android.util.Log.w("SamsungLocal", "Unable to release model resources", error);
        }
    }

    private static synchronized ClassLoader engineLoader(Context context, String apk, File directory) {
        if (!apk.equals(loadedApk)) {
            engineLoader = new DexClassLoader(apk, null, directory.getPath(), context.getClassLoader());
            loadedApk = apk;
        }
        return engineLoader;
    }

    private static ParcelFileDescriptor open(File file) throws IOException {
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private static ZipEntry required(ZipFile archive, String name) throws IOException {
        ZipEntry entry = archive.getEntry(name);
        if (entry == null) throw new IOException("Missing resource " + name);
        return entry;
    }

    private static File extract(ZipFile archive, String name, File directory) throws IOException {
        ZipEntry entry = required(archive, name);
        File file = new File(directory, new File(name).getName());
        if (file.isFile() && file.length() == entry.getSize()) return file;
        File temp = File.createTempFile("model-", ".tmp", directory);
        try {
            try (InputStream stream = archive.getInputStream(entry); FileOutputStream output = new FileOutputStream(temp)) {
                if (!temp.setReadOnly()) throw new IOException("Unable to protect extracted model files");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return file;
        } finally {
            Files.deleteIfExists(temp.toPath());
        }
    }
}
