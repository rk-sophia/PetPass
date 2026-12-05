# Pet Pass Android

App Android para tutores do Pet Pass. Permite cadastrar pets, agendar serviços, solicitar adesão a um plano em uma loja credenciada e resgatar vouchers. O portal fornece o catálogo, as unidades aprovadas, a situação da adesão e a cota de vouchers.

## Requisitos

| Item | Requisito |
| --- | --- |
| IDE | Android Studio com suporte ao Android Gradle Plugin 9.0.1 |
| Gradle e Java | Gradle Wrapper 9.1.0 e JDK 17 ou superior compatível com o Gradle. No Android Studio, use o JDK integrado para o Gradle. |
| SDK da compilação | Android SDK Platform 36 (Android 16), SDK Build-Tools 36.0.0 e SDK Platform-Tools, instalados pelo SDK Manager |
| Android do dispositivo | Android 13 (API 33) ou superior |
| Emulador | Um dispositivo virtual como Pixel 7, com imagem Android 16 (API 36) e Google APIs ou Google Play |
| Aparelho físico | Android 13 ou superior. Para instalar via ADB, ative a depuração USB. Para escanear QR, use um aparelho com câmera e conceda a permissão no app. |

É possível digitar o código de cinco dígitos do voucher em um emulador sem câmera. Para testar a leitura pela câmera, exiba o QR em outra tela e aponte um aparelho físico para ele.

Consulte a [tabela oficial de compatibilidade do Android Gradle Plugin 9.0.1](https://developer.android.com/build/releases/agp-9-0-0-release-notes#compatibility) se precisar configurar o JDK ou o SDK manualmente.

## Executar

```bash
git clone --branch viny-app https://github.com/rk-sophia/PetPass.git
cd PetPass
```

1. Abra a pasta `PetPass` no Android Studio e aguarde a sincronização do Gradle.
2. Crie um emulador pelo **Device Manager** ou conecte um aparelho compatível. Confira a conexão com `adb devices` se estiver usando o terminal.
3. Selecione a configuração **app** e clique em **Run** para instalar a variante `debug`.

Para rodar os testes unitários e montar o APK pelo terminal, configure o caminho do SDK no `local.properties` gerado pelo Android Studio ou na variável `ANDROID_HOME`, e execute na raiz do projeto:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

No Windows, use `gradlew.bat` no lugar de `./gradlew`. Se houver mais de um dispositivo conectado, use `adb -s ID_DO_DISPOSITIVO install -r app/build/outputs/apk/debug/app-debug.apk`.

## Conectar ao portal e à API

O APK pode ser compilado sem a API em execução. O login e os fluxos de adesão e resgate precisam dos serviços configurados. Para subir o portal e a API, siga o [guia de execução do repositório web](https://github.com/vinioff/petpass/blob/feat/app/petpass/LEIA-ME.md) e leia a [documentação de integração mobile](https://github.com/vinioff/petpass/blob/feat/app/petpass/docs/INTEGRACAO_APP_MOBILE.md), especialmente a seção **Adesão a plano por loja credenciada**.

Confira a API no computador que hospeda o portal:

```bash
curl -fsS http://localhost:3000/health
curl -fsS http://localhost:3000/v1/planos
```

- **Emulador Android Studio** — a variante `debug` usa `http://10.0.2.2:3000` por padrão. O endereço aponta para o computador hospedeiro.
- **Aparelho físico** — coloque o aparelho e o computador na mesma rede de testes. Configure `PETPASS_BIND_ADDRESS` no portal com o IP do computador nessa rede e compile o APK com o mesmo IP.
- **Servidor remoto** — use a origem HTTPS. Em `debug`, passe `-PpetpassApiBaseUrl=https://DOMINIO`. Para gerar um build de distribuição, configure `-PpetpassReleaseApiBaseUrl=https://DOMINIO`.

Exemplo para um aparelho físico, substituindo o IP pelo endereço do computador:

```bash
./gradlew :app:assembleDebug -PpetpassApiBaseUrl=http://192.168.1.20:3000
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Passe apenas a origem da API nas propriedades Gradle. O app acrescenta `/v1` às rotas. O login usa o mesmo projeto Firebase do portal. Use uma conta de teste com e-mail verificado, perfil de tutor ativo e termos vigentes aceitos no portal. Mantenha senhas, tokens e arquivos `.env` fora do repositório.

## Testar adesão e leitura de QR

1. No Android, entre com a conta de tutor. Abra **Planos**, escolha **Solicitar adesão na loja**, selecione a unidade credenciada e confirme. O app deve mostrar **Adesão solicitada**.
2. No [repositório do portal Pet Pass](https://github.com/vinioff/petpass/tree/feat/app/petpass), leia a [documentação de integração](https://github.com/vinioff/petpass/blob/feat/app/petpass/docs/INTEGRACAO_APP_MOBILE.md) para preparar as contas e a unidade de teste. No portal em execução, entre com a conta da loja escolhida, abra **Solicitações de adesão** e ative o pedido.
3. Volte ao Android e toque em **Atualizar planos**. Confira **Plano ativo** e a cota apresentada pelo servidor.
4. No painel de uma loja ativa, use **Gerar check-in** e selecione um serviço incluído no plano. No Android, abra **Resgatar voucher** e escolha **Ler QR**. Também é possível usar **Digitar código** com os cinco dígitos do mesmo check-in.
5. Revise e confirme o resgate. Confira a loja, o serviço e a cota restante no comprovante.

Os testes unitários usam respostas simuladas. Para validar o fluxo completo, use o portal e a API em execução com contas de homologação.
