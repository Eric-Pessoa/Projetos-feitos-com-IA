# Notas: guia de uso detalhado

Aplicativo Android de notas pessoais, com título, texto e categorias opcionais.
A lista começa pelas notas atualizadas mais recentemente e carrega as prévias
de 12 em 12 ao rolar para baixo. **Recentes** indica o total de notas que
correspondem ao filtro, mesmo que nem todas tenham sido carregadas.

Toque em **+** e escolha **Nova nota** ou **Academia** (ícone de halter).
Nos dois casos, o título começa com a data local do celular em `dd/MM/aaaa`
e pode ser editado. O halter também seleciona a categoria **Academia** seguida
do ano atual (por exemplo, **Academia 2026**). Se ela ainda não existir,
será criada ao abrir o modelo. A nota só é gravada ao tocar em **Salvar**.
Para fechar o menu, toque fora dele, em **×** ou em Voltar.

Toque em uma prévia para editar. O texto ocupa o espaço disponível abaixo do
título e das categorias. É necessário informar um título para salvar.

Para excluir, mantenha a prévia pressionada e toque em **Excluir nota**.
A exclusão é imediata, sem confirmação. Toque fora do menu para fechá-lo
sem excluir.

Toque em **+ Categoria** na lista ou no editor, digite um nome sem vírgulas e
toque em **Criar categoria**. Volte ao editor e use **Selecionar** para marcar
uma ou mais categorias e **Aplicar** para confirmar. As categorias das notas
antigas ou importadas entram no cadastro automaticamente. Apagar a última nota
de uma categoria não apaga a categoria.

Na lista, use **Categorias** para filtrar: somente notas que
contenham **todas** as categorias selecionadas serão exibidas. A comparação
ignora maiúsculas/minúsculas e espaços ao redor de cada categoria.

Uma instalação nova começa sem notas nem categorias. Ao atualizar das versões
1.5 a 1.7, o app remove os exemplos originais que consegue identificar e as
categorias de teste reconhecidas que não estão em uso. Notas editadas e
importadas são preservadas. A limpeza não se repete ao reabrir o app.

As notas ficam no armazenamento do aplicativo no celular. Desinstalar o
aplicativo ou limpar seus dados apaga as notas; não há sincronização ou backup
automático.

## Importar e exportar TXT

- Na lista, toque no ícone de importar (seta para baixo), escolha **Arquivos
  TXT** e selecione um ou mais arquivos `.txt`. Selecione Google Drive no menu
  do seletor Android; o Drive deve estar disponível e conectado à sua conta.
- Na lista, toque na seta para cima e selecione o título de uma nota para
  exportá-la individualmente ou **Todas em um TXT** para reunir todas as notas
  salvas em um único arquivo, mesmo com filtros ativos. Escolha a pasta do
  Google Drive no seletor do Android.
- Para restaurar o conjunto como notas separadas, importe o TXT sem editá-lo.
  Ele preserva a ordem, as datas de atualização e as categorias, inclusive
  quando há títulos iguais. Importar o arquivo outra vez cria duplicatas.
- Arquivos do app Notas preservam título, categorias e texto, inclusive linhas
  em branco. Um TXT comum em UTF-8 vira uma nova nota: o nome do arquivo é o
  título, o conteúdo é o texto e as categorias ficam vazias. Importar novamente
  cria outra nota; não substitui nem sincroniza notas existentes.
- É possível importar até 50 arquivos por vez e 5 milhões de caracteres no
  total. O limite de 5 MB é por nota, não pelo tamanho do arquivo que reúne
  todas as notas. A importação de uma coleção aceita até 10.000 notas.
  Se algum arquivo falhar, nenhum dos selecionados é importado.

## Importar banco de notas

No ícone de importar, escolha **Banco de notas (DB)** → **Selecionar banco**
e selecione um arquivo SQLite no Drive. São aceitos:

- Bancos do Notas com tabela `notes` e colunas de texto `title`, `body` e `categories`.
- Backups do BlackNote com tabelas `note` e `category`. O app importa as notas
  de texto ativas com suas categorias e datas de modificação. Quando o título
  está vazio, usa a primeira linha da sugestão do BlackNote ou do texto. Notas
  sem categoria continuam sem categoria. Notas apagadas ou protegidas por
  senha e categorias protegidas ficam de fora, assim como imagens e itens de listas.

É necessário um banco íntegro em um único arquivo, com até 25 MB, 10.000
notas e 5 milhões de caracteres no total.

Cada registro é inserido como uma nota independente, preservando título, texto e
categorias; a importação não gera arquivos TXT no Drive. As notas existentes não
são substituídas e importar o mesmo banco novamente cria duplicatas. Caso algum
registro seja inválido, nenhuma nota do banco será importada.

As transferências dependem do aplicativo/provedor escolhido e da conexão dele.
Escolher outro local no seletor também é possível. Faça cópias regularmente:
o aplicativo não envia notas ao Drive automaticamente.

## Instalação

Transfira o APK para o celular Android 6.0 ou mais recente e abra-o para instalar.
Se solicitado, autorize a instalação de aplicativos da origem usada para abrir
o arquivo. O APK de teste é assinado com uma chave de depuração; versões futuras
precisam usar a mesma chave para atualizar o aplicativo sem desinstalá-lo.
