# Mimo

Aplicativo Android do assistente de IA **Mimo**, construído com Kotlin, Jetpack Compose, Material 3, Firebase AI Logic, Cloud Firestore e Login com Google (Credential Manager).

## Recursos

- Chat com IA (modos DeepSearch e Think)
- Entrada de voz e leitura de respostas
- Anexo de imagens e geração de imagens
- Histórico sincronizado na nuvem com Firebase Firestore
- Aba integrada de Mangás
- Login com Google (botão único na tela inicial)

## Como gerar e instalar o APK pelo GitHub

1. Envie este projeto para o seu repositório no GitHub (use o botão do GitHub no AI Studio).
2. No GitHub, abra a aba **Actions**.
3. O workflow **Android APK Build** roda automaticamente a cada envio para `main`/`master` (ou manualmente via **Run workflow**).
4. Ao finalizar, abra a execução concluída e baixe o artefato **`mimo-debug-apk`**.
5. Extraia o arquivo `app-debug.apk`, envie para o seu celular Android e autorize a instalação de fontes desconhecidas para instalar.

### Publicar em Releases (tags)

Para publicar o APK automaticamente na aba **Releases**:

```bash
git tag v1.0.0
git push origin v1.0.0
```

## Assinatura e Login com Google (Secrets opcionais)

O login com Google depende do certificado SHA-1 registrado no Firebase (`app/google-services.json`).

- **Build Debug no GitHub Actions**: o workflow usa o secret `DEBUG_KEYSTORE_BASE64` (se definido) ou decodifica `debug.keystore.base64` para manter o mesmo SHA-1 de debug já registrado no Firebase. Caso nenhum dos dois exista, gera uma chave temporária apenas para compilar o APK.
  > **Nota de segurança:** `debug.keystore.base64` serve apenas para testes de desenvolvimento. Para distribuição pública, configure uma chave de release própria.
- **Build Release assinado (opcional)**: em **Settings > Secrets and variables > Actions**, adicione:
  - `RELEASE_KEYSTORE_BASE64`: arquivo `.jks` (alias `upload`) codificado em base64
  - `STORE_PASSWORD`: senha do keystore
  - `KEY_PASSWORD`: senha da chave
  - Depois, registre o SHA-1 dessa chave de release no Firebase Console para que o Login com Google funcione na versão de produção.

## Compilação local

Requisitos: **JDK 21** e **Android SDK** configurados.

```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

O APK será gerado em `app/build/outputs/apk/debug/app-debug.apk`.
