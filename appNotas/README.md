# 📓 Notas

Aplicativo Android de bloco de notas com tema preto e verde, feito para uso pessoal com ajuda de IA.

## 📲 Instalar no celular

### 👉 [Clique aqui para pegar o APK e teste no seu celular](https://github.com/Eric-Pessoa/Projetos-feitos-com-IA/raw/main/appNotas/Notas.apk)

- Caminho do arquivo no repositório: [`appNotas/Notas.apk`](Notas.apk)
- Requer Android 6.0 ou mais recente.
- Abra o link no celular, baixe o arquivo e toque nele para instalar. Se o Android pedir, permita a instalação de apps de fontes desconhecidas para o navegador ou gerenciador de arquivos que você usou.
- É um APK de teste, assinado com chave de depuração e fora da Play Store.

## O que o app faz

- **Notas:** criar, editar e excluir, com título, texto e categorias. A lista mostra as mais recentes primeiro, em 2 colunas, carregando de 12 em 12 ao rolar.
- **Categorias:** tela própria para cadastrar; nas notas você seleciona as que já existem. O filtro aceita várias categorias e mostra as notas que têm **todas** elas.
- **Atalhos:** o botão **+** abre um menu com *Nova nota* ou *Academia* (modelo com a data de hoje no título e a categoria "Academia" + ano, criada se ainda não existir). Segurar uma nota abre a opção de excluir, sem confirmação.
- **Google Drive:** exporta uma nota ou todas em TXT e importa TXT e bancos `.db` (do Notas ou do BlackNote) pelo seletor de arquivos do Android.

Mais detalhes de uso e limites de importação: [GUIA-DE-USO.md](GUIA-DE-USO.md).

## Tecnologia

Java nativo, SQLite e interface criada em código, sem bibliotecas de terceiros no app. Testes com JUnit e Robolectric. `minSdk 23`, `targetSdk 34`.

## Compilar

Abra a pasta no Android Studio (JDK 17 e Android SDK 35) ou execute `gradlew.bat assembleDebug` (Windows) / `./gradlew assembleDebug`. O APK é gerado em `app/build/outputs/apk/debug/Notas.apk`.
