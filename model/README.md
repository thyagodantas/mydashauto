# Modelo 3D

O app usa `app/src/main/assets/car.bin`, já pronto. Só siga estes passos para gerar o arquivo de novo (Node.js 18+):

1. Baixe [Chevrolet Tracker 2](https://sketchfab.com/3d-models/chevrolet-tracker-2-11af5e8331e742238e4c5fb121960df6) em formato GLB.
2. Salve como `model/src/tracker.glb`.
3. Rode `node model/convert.mjs`.

O script é feito sob medida para esse arquivo: os números de materiais e peças mudam de modelo para modelo. Trocar de carro hoje exige adaptar esses números. Um formato mais simples está nos planos.
