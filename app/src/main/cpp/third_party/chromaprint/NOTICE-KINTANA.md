# Notices de dépendances natives

## Chromaprint

- Source officielle : <https://github.com/acoustid/chromaprint>
- Version/tag vendored : **v1.6.2** (dépôt source fourni sous `/tmp/chromaprint-1.6.2`)
- Le code source amont et son `LICENSE.md` sont conservés dans ce répertoire ; le texte intégral LGPL-2.1 est fourni dans `COPYING.LGPL-2.1`.
- Le projet amont indique que son code propre est sous MIT, mais que la copie de code FFmpeg incluse rend Chromaprint dans son ensemble soumis à LGPL-2.1. Par prudence, KINTANA traite la bibliothèque complète `libchromaprint.so` comme LGPL-2.1. La bibliothèque reste distincte et partagée ; les sources et fichiers de build amont sont distribués avec elle.
- Options de compilation KINTANA : `FFT_LIB=kissfft`, `KISSFFT_SOURCE_DIR=src/3rdparty/kissfft`, `USE_INTERNAL_AVRESAMPLE=ON`, `BUILD_TESTS=OFF`, `BUILD_TOOLS=OFF`, `BUILD_SHARED_LIBS=ON`.
- Le rééchantillonneur interne amont doit rester activé : sans lui, `AudioProcessor::Reset()` refuse les fréquences PCM autres que 11025 Hz. Comme le décodeur Kotlin peut fournir du PCM à 44100 ou 48000 Hz sans rééchantillonnage, désactiver `USE_INTERNAL_AVRESAMPLE` empêcherait ces empreintes d’être fiables. Aucun rééchantillonneur alternatif n’est ajouté.
- L’appelant fournit du PCM signé 16 bits et transmet à Chromaprint le taux d’échantillonnage réel et le nombre de canaux de ce PCM ; Chromaprint effectue alors son traitement/rééchantillonnage interne.

## KissFFT

Chromaprint v1.6.2 inclut les sources KissFFT sous `src/3rdparty/kissfft/`. Les notices amont `COPYING` et `LICENSES/BSD-3-Clause` y sont conservées. KissFFT est sous BSD-3-Clause ; son avis de copyright et les conditions de redistribution s’appliquent en plus de ceux de Chromaprint.

## Wrapper JNI KINTANA

Le wrapper local `app/src/main/cpp/chromaprint_jni.cpp` reçoit uniquement des tableaux PCM `short[]` et appelle la bibliothèque locale. Il ne lit pas de fichier audio, n’envoie aucune donnée sur le réseau et n’effectue aucun lookup AcoustID. Chaque appel à `nativeCreate` crée un contexte, appelle `chromaprint_new(CHROMAPRINT_ALGORITHM_DEFAULT)`, puis `chromaprint_start` avec le vrai taux d’échantillonnage et le vrai nombre de canaux ; le wrapper ne modifie pas les options Chromaprint. Les symboles JNI sont ceux de la classe attendue `com.omik.myapplication.audio.ChromaprintNative` : `nativeCreate`, `nativeFeed`, `nativeFinish`, `nativeGetFingerprint` et `nativeFree`.
