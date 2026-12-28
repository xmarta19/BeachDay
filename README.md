# BeachDay

App Android que ajuda a escolher a melhor praia para o teu dia. Cada uma das 981 praias recebe uma nota de 0 a 10, calculada com as previsões do IPMA.

https://github.com/user-attachments/assets/4b3f43df-94e8-4f79-9e79-5e21f0219135

## Ecrãs principais

![Oito ecrãs da app: escolher o dia, ranking, detalhe da praia, editar perfil, favoritas, registar visita, histórico e perfis](docs/capturas/ecras.png)

## Funcionalidades

- **Ranking para 3 dias**, com pesquisa e filtros por região e tipo de praia.
- **Ordenar por nota ou por distância**, com as praias mais próximas primeiro.
- **Detalhe da praia:** condições, pontos perdidos em cada uma, avisos do IPMA, mapa e direções.
- **Perfis:** cada pessoa define os seus limites e quanto pesa cada condição.
- **Favoritas e histórico de visitas**, com nota e comentário.
- **Uso sem internet:** mostra a última previsão guardada.
- **Conta opcional:** entrar com email ou Google guarda os dados na nuvem e sincroniza-os entre telemóveis. Também dá para usar como convidado.
- **Tema** claro, escuro ou igual ao do sistema.

## Tecnologias

| Área | Tecnologia |
|---|---|
| Linguagem e interface | Kotlin, Jetpack Compose, Material 3 |
| Navegação | Navigation Compose |
| Armazenamento local | Room, SharedPreferences |
| Rede | Retrofit, Gson |
| Conta e nuvem | Firebase Authentication, Cloud Firestore, Credential Manager |
| Mapa e imagens | osmdroid, Coil |

## Instalar

1. Descarregar o APK mais recente em [**Releases**](https://github.com/xmarta19/BeachDay/releases).
2. Abrir o ficheiro no telemóvel e aceitar a instalação.

Funciona a partir do Android 7.0. A primeira abertura precisa de internet, para obter as previsões.

<details>
<summary>Compilar a partir do código</summary>

Clonar o repositório, abrir a pasta no Android Studio, esperar pelo Sync do Gradle e carregar em **Run**.

```
git clone https://github.com/xmarta19/BeachDay.git
```

O Firebase já está configurado. O login com Google só funciona em versões assinadas com uma chave registada no Firebase, por isso, noutro computador, usa-se o email ou o modo convidado.

</details>

## Arquitetura

A app segue o padrão **MVVM** (Model-View-ViewModel), que separa o que se vê no ecrã, o estado do ecrã e os dados.

![Arquitetura da app: os ecrãs usam os ViewModels, que usam o PraiaRepository e a Sincronizacao, que vão buscar os dados ao IPMA, ao Room e ao Firestore](docs/capturas/arquitetura.png)

| Parte | O que faz | Pasta |
|---|---|---|
| **View** | Mostra os dados e recebe os toques | `ui/` |
| **ViewModel** | Guarda o estado do ecrã e pede os dados | `ui/praias/`, `ui/conta/` |
| **Model** | Obtém e guarda os dados, e calcula a nota | `data/`, `domain/` |

O código está em [`app/src/main/java/pt/umaia/beachday`](app/src/main/java/pt/umaia/beachday).

**Fluxo dos dados:** as previsões do IPMA são guardadas no Room, e os ecrãs mostram sempre as que lá estão. É por isso que a app também funciona sem internet. Ao abrir, a app renova as previsões com mais de 30 minutos.

## Como é calculada a nota

Cada praia começa com 10 pontos e perde pontos quando as condições pioram. Quanto perde depende do perfil escolhido.

### Perfil predefinido: "Apanhar sol"

É o que a app usa no início e tem valores fixos:

| Condição | Pontos perdidos |
|---|---|
| Temperatura máxima | 0 a partir de 25 °C, 2 a partir de 18 °C, 4 abaixo disso |
| Probabilidade de chuva | 0 até 15%, 1 até 30%, 3 até 60%, 5 acima disso |
| Vento | 2 se for forte, 3 se for muito forte |
| Altura do mar | 2 a partir de 1,5 m, 3 acima de 2,5 m |
| Temperatura da água | 1 abaixo de 20 °C, 2 abaixo de 15 °C, 3 abaixo de 10 °C |

### Perfis personalizados

Cada pessoa pode criar os seus perfis e editá-los quando quiser. Em cada condição escolhe o limite e quantos pontos se perdem se ele falhar, de 0 a 10. Também escolhe o tipo de praia: todas, só mar ou só fluviais.

### Regras iguais em todos os perfis

- **Limites da nota:** o mínimo é 0 e o máximo é 10, mesmo que se percam mais de 10 pontos.
- **Praias fluviais:** a nota conta só com a temperatura do ar, a chuva e o vento, porque num rio não há previsão das ondas nem da água.
- **Avisos do IPMA:** uma praia com aviso laranja ou vermelho nesse dia mostra "Aviso do IPMA" e aparece no fim da lista ordenada por nota, mesmo que tenha boa nota. A nota não muda.

## Dados

- **Previsões e avisos:** [API pública do IPMA](https://api.ipma.pt), a única fonte de meteorologia usada.
- **Praias:** [`praias.json`](app/src/main/assets/praias.json), com dados do OpenStreetMap. © OpenStreetMap contributors, licença [ODbL](https://www.openstreetmap.org/copyright).
- **Mapa:** OpenStreetMap.

Cada praia usa a previsão do local do IPMA mais próximo, por isso praias vizinhas podem ter a mesma nota.

## Privacidade

A conta é opcional e a app não pede acesso aos contactos nem aos ficheiros.

| Dados | Como convidado | Com conta |
|---|---|---|
| Favoritas, visitas e perfis | No telemóvel | No telemóvel e no Firestore |
| Email (e nome e foto, com Google) | Não é pedido | No Firebase Authentication |
| Password | Não é pedida | Gerida pelo Firebase. Também se pode guardar no gestor de passwords do telemóvel |

- **Localização:** só é pedida ao ordenar por distância. É aproximada, e a app não a guarda nem a envia. Quem recusar continua a usar tudo o resto.
- **Acesso:** as [regras do Firestore](firestore.rules) só deixam cada pessoa ler e alterar os seus próprios dados.
- **Apagar:** a conta e a cópia na nuvem podem ser apagadas na app, no painel da conta.
- **IPMA:** os pedidos de previsões não levam dados pessoais.

## Testes

São 34 testes automáticos, que confirmam se algum erro passou despercebido:

- **Nota:** cada condição tira os pontos certos, mesmo em cima do limite (por exemplo, com 24,9 °C já se perdem 2). Também se testam os perfis personalizados e o que acontece quando faltam os dados do mar.
- **Avisos do IPMA:** só contam os laranja e vermelhos, na zona da praia e enquanto estão ativos. Essas praias vão para o fim da lista.
- **Sincronização:** com dois telemóveis na mesma conta, um não apaga o que o outro guardou, e o que foi apagado não volta a aparecer.
- **Base de dados:** ao atualizar a app, as favoritas, as visitas e os perfis continuam lá.
- **Distância:** o cálculo dos quilómetros está certo e as praias mais próximas aparecem primeiro, sem mudar a nota.
- **Vento e pesquisa:** a app sabe se o vento vem do mar ou de terra, e a pesquisa ignora acentos e maiúsculas.

### Correr os testes

| Pasta | Testes | Precisa de emulador |
|---|---|---|
| [`app/src/test`](app/src/test/java/pt/umaia/beachday) | Nota, avisos, sincronização, distância, vento e pesquisa | Não |
| [`app/src/androidTest`](app/src/androidTest/java/pt/umaia/beachday) | Base de dados e envio para a nuvem | Sim |

No Android Studio, clicar com o botão direito na pasta e escolher **Run Tests**.

## Limitações

- O IPMA só tem previsão do mar para 3 dias. Se ela faltar, a nota usa só o tempo e a app avisa.
- A previsão é a do local do IPMA mais próximo e não a da própria praia.
- Nas visitas só se pode guardar uma nota e um comentário. Não dá para juntar fotos ou videos.
- A distância é aproximada e em linha reta. Não conta com as estradas nem com o tempo de viagem.

## Autoria

Marta Alberto Vieira Moreira  
Licenciatura em Informática, UMAIA, 2026/2027
