#!/bin/sh
# Instala o MyDashAuto pelo instalador do Android, com a Play Store como origem.
# Pelo "adb install", o Android Auto recusa o app em carro de verdade.
set -e
# Uso: instalar.sh [arquivo.apk]. Sem arquivo, usa o APK compilado neste projeto.
ADB=${ADB:-adb}
APK=${1:-"$(dirname "$0")/../app/build/outputs/apk/debug/app-debug.apk"}
[ -f "$APK" ] || { echo "Não achei o APK: $APK"; exit 1; }
APP=io.github.thyagodantas.mydashauto
NAME=MyDashAuto-instalar.apk

"$ADB" push "$APK" "/sdcard/Download/$NAME"
"$ADB" shell content call --uri content://media --method scan_file --arg "/storage/emulated/0/Download/$NAME" >/dev/null
sleep 1
ID=$("$ADB" shell "content query --uri content://media/external/file --projection _id --where \"_display_name='$NAME'\"" | sed -n 's/.*_id=\([0-9]*\).*/\1/p' | tail -1)
[ -n "$ID" ] || { echo "O celular não encontrou o arquivo enviado."; exit 1; }

"$ADB" shell input keyevent KEYCODE_WAKEUP
"$ADB" shell am start -a android.intent.action.INSTALL_PACKAGE \
  -d "content://media/external/file/$ID" -t application/vnd.android.package-archive \
  --grant-read-uri-permission \
  --es android.intent.extra.INSTALLER_PACKAGE_NAME com.android.vending \
  --ez android.intent.extra.NOT_UNKNOWN_SOURCE true >/dev/null

printf "Confirme a instalação na tela do celular e aperte Enter aqui. "
read -r _
"$ADB" shell rm -f "/sdcard/Download/$NAME"
INFO=$("$ADB" shell dumpsys package $APP)
if echo "$INFO" | grep -q "installerPackageName=com.android.vending" &&
   echo "$INFO" | grep -q "initiatingPackageName=com.google.android.packageinstaller"; then
  echo "Pronto: instalado do jeito que o Android Auto aceita."
else
  echo "O registro de instalação não ficou certo. O app não deve aparecer no carro."
  exit 1
fi
