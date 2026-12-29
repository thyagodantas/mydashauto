# Como contribuir

*[English](CONTRIBUTING.en.md)*

Toda ajuda é bem-vinda: relatar um erro, testar em outro carro, melhorar o texto ou mandar código.

## Relatar um erro

Abra uma Issue com o modelo do celular, a versão do Android e do Android Auto, o carro ou central, e o que aconteceu. Uma foto da tela ajuda. Cubra endereços e nomes antes de enviar.

## Mandar código

1. Para uma mudança grande, abra uma Issue antes, para combinarmos o caminho.
2. Faça um fork e crie uma branch.
3. Rode `./gradlew assembleDebug lintDebug`.
4. Teste no [simulador](https://developer.android.com/training/cars/testing/dhu), de dia e de noite, em tela cheia e dividida.
5. Abra o Pull Request contando o que mudou, com uma imagem se mexeu na tela.

## Onde fica cada coisa

O código é Java 17, em `app/src/main/java/io/github/thyagodantas/mydashauto`.

| Parte | Classes |
| --- | --- |
| Entrada no carro | `DashCarService`, `DashSession`, `DashboardScreen` |
| Cena 3D | `CarRenderer`, `Scenery`, shaders em `assets` |
| Painel e menu | `Dashboard`, `NavMenu`, `Brush` |
| Busca e lugares | `SearchScreen`, `PlaceSearch`, `Places` |
| Rota | `Navigator`, `Trip`, `Route`, `MediaAccess` |
| Música | `MediaHub` |
| GPS, rua e clima | `Telemetry`, `Streets`, `MapTile`, `Outside` |

## O que manter

- Nada cobre o carro, e nenhum texto sai do cartão.
- A tela serve para quem está dirigindo: poucas coisas, letras grandes, sem distração.
- Sem conta, sem anúncio e sem serviço que exija chave.
- Dado novo enviado para fora precisa aparecer na seção Privacidade do README.
- Modelo 3D só com licença que permita redistribuir, com o autor em [CREDITS.md](CREDITS.md).

Ao contribuir, você concorda em publicar seu código sob a licença [MIT](LICENSE).
