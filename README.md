<p align="center"><img src="art/logo.svg" width="128" alt="Logo do MyDashAuto"></p>
<h1 align="center">MyDashAuto</h1>
<p align="center">Seu carro em 3D no painel do Android Auto.</p>

![Demonstração: o carro gira, o farol acende, a busca abre e a viagem começa](docs/demo.gif)

| Andando de dia | Andando à noite |
| --- | --- |
| ![Painel de dia, com o carro andando](docs/dia.jpg) | ![Painel à noite, com os faróis acesos](docs/noite.jpg) |
| **Parado** | **Parado, com o farol aceso** |
| ![Carro parado de dia, em modo showroom](docs/parado.jpg) | ![Carro parado à noite, em modo showroom](docs/farol.jpg) |
| **Lugares salvos** | **Busca** |
| ![Menu Navegar com a lista de lugares salvos](docs/navegar.jpg) | ![Resultados da busca por shopping, com distância e estrela para salvar](docs/busca.jpg) |

As telas são do app, com dados de demonstração.

*[Read this in English](README.en.md)*

## O que ele faz

- **Carro em 3D** que gira com o dedo. Parado, vira showroom; andando, a rua passa com prédios e árvores.
- **Farol de verdade:** quando o carro avisa que o farol acendeu, o painel escurece e o farol 3D acende.
- **Viagem:** km rodados e, com rota no Google Maps, quanto falta, hora de chegada e próxima manobra.
- **Música:** capa e controles do que estiver tocando.
- **Clima e alerta de farol** em rodovia, chuva, neblina ou depois que escurece.
- **Abre sozinho** ao conectar, se foi o último app de navegação usado.

Por enquanto só existe um carro: a **Chevrolet Tracker 2022 preta**.

## Situação

Projeto em começo. Funciona no simulador oficial do Android Auto (800x480 e 1280x720).

**Em carro de verdade:** o `adb install` não serve, porque o Android Auto recusa o app mesmo com "Fontes desconhecidas" ligada. O `scripts/instalar.sh` usa o instalador do próprio Android, com a Play Store como origem, e assim o app passa na verificação (Android Auto 18.2). Funcionou num carro de verdade. O Google pode mudar essa regra quando quiser. A explicação completa está [nesta análise](https://github.com/AndreyPavlenko/Fermata/issues/846).

## Instalar

Precisa de Android 10 ou mais novo e do [adb](https://developer.android.com/tools/releases/platform-tools) no computador.

1. Baixe `MyDashAuto-1.0.1.apk` e `instalar.sh` na [página da versão](https://github.com/thyagodantas/mydashauto/releases/latest). Com o celular no cabo e a depuração USB ligada, rode na pasta dos dois arquivos:

   ```bash
   sh instalar.sh MyDashAuto-1.0.1.apk
   ```

   Só abrir o APK no celular instala o app, mas ele não aparece no carro.

2. Abra o MyDashAuto no celular e libere localização, notificações e o controle de música.
3. Conecte no carro e abra o MyDashAuto pela lista de apps.

Instale toda atualização pelo mesmo script. Se instalar de outro jeito, o app some do carro. Para testar sem carro, use o [simulador](https://developer.android.com/training/cars/testing/dhu).

Para usar junto com o Waze ou o Maps, abra o mapa e depois **Dash ao lado**.

### Compilar

Com JDK 17 e Android SDK:

```bash
./gradlew assembleDebug
scripts/instalar.sh
```

O APK compilado por você tem outra assinatura. Para trocar entre ele e o da página da versão, desinstale o app antes. Isso apaga os lugares salvos.

## Navegar

**Navegar** busca um lugar por texto ou voz e manda a rota para o Waze ou o Google Maps. O botão no alto da tela troca o app de mapa.

Com o celular bloqueado, o Android não deixa o app de mapa abrir na tela dele. Nesse caso o painel guarda a rota e avisa: toque no ícone do Waze ou do Maps na barra do carro, e a navegação começa sozinha.

- Os resultados aparecem enquanto você digita. Tocar no endereço inicia a rota.
- Tocar na estrela ao lado salva o lugar com o nome que você quiser. Os lugares salvos aparecem no começo do menu.
- **Encerrar rota** tira o destino do painel e termina a rota no app de mapa. O Waze não tem um botão só para a rota, então ele é desligado.
- **Editar** muda o nome, muda o endereço ou apaga.

Com o Google Maps, o painel mostra distância, hora de chegada, instrução e seta da curva. O Waze só informa a próxima curva, e só depois que o mapa dele foi aberto na tela do carro. Por isso, com o Waze, distância e chegada são calculadas pelo painel, sem trânsito, e a hora aparece com "~".

## O que o Android Auto não deixa

- Esconder a barra lateral ou inferior.
- Trocar para a tela do Waze ou do Maps por um botão do painel. É preciso tocar no ícone deles na barra.
- Manter a navegação do Maps rodando quando ela foi iniciada na tela do carro e o painel volta para a frente. O próprio Maps pausa e continua ao ser reaberto. Para ver os dois, use **Dash ao lado**.
- Ler a rota do Waze, que não informa distância nem chegada para outros apps.

## Privacidade

Sem conta, sem anúncio e sem servidor próprio. O app só envia:

- o quadrado do mapa onde você está (uns 2 km), para saber o nome da rua;
- sua posição arredondada para uns 10 km, para o clima;
- o que você digita na busca de lugares, já durante a digitação, com a posição arredondada para uns 10 km, para o [Photon](https://photon.komoot.io). Endereço com número, ou que o Photon não achar, vai com a região para o serviço de endereços do Android;
- sua posição e o destino, para o [servidor de rotas do OpenStreetMap](https://routing.openstreetmap.de), só enquanto há um destino escolhido no painel e o mapa não informa a distância.

O acesso às notificações é exigido pelo Android para controlar a música. Das notificações, o app só lê as do Google Maps e do Waze, para a rota. Elas não são guardadas. Os lugares salvos ficam só no celular.

## Planos

- [ ] Escolher o carro
- [ ] Trocar a cor da pintura e do farol
- [ ] Guia para a comunidade adicionar carros
- [ ] Interface em inglês

## Contribuir

O projeto é aberto e aceita contribuições: erros, ideias, testes em outros carros e código. O código é Java 17, com a Android for Cars App Library e OpenGL ES 3. Comece pelo [CONTRIBUTING.md](CONTRIBUTING.md).

Para testar sem carro, use o [Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu). Nas versões de depuração, `adb shell setprop debug.mydash.demo 1` mostra dados de exemplo e `debug.mydash.speed 60` simula velocidade. Feche e abra o app depois de mudar.

## Licença

Código sob [MIT](LICENSE). O modelo 3D é de UZBEK 3D, sob CC BY 4.0: veja [CREDITS.md](CREDITS.md).

Use com responsabilidade: não mexa na tela dirigindo. Projeto independente, sem vínculo com Google ou Chevrolet.
