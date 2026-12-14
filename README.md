# ❄ Frezzer

App de Android que **congela** otras apps de tu móvil: desaparecen del cajón de apps, no se pueden abrir y **no se ejecutan ni en segundo plano** (sin notificaciones, alarmas ni trabajos ocultos). Sus datos no se borran: al descongelarlas vuelven tal cual estaban.

Funciona **sin root y sin quitar tus cuentas**, gracias a [Shizuku](https://shizuku.rikka.app/), que deja a la app ejecutar `pm disable-user` con los permisos de adb. Si lo prefieres, también puede funcionar como **Device Owner** (sección 7).

> Solo funciona en Android (8.0 o superior). iOS no permite que una app bloquee otras.

---

## 1. Qué necesitas en el ordenador (solo si quieres compilar tú)

- **JDK 17** (por ejemplo, [Temurin 17](https://adoptium.net/)).
- **VS Code** con la extensión *Kotlin* (opcional, solo para editar).
- **Android SDK**, sin necesidad de Android Studio:
  1. Descarga las *Command line tools only* de <https://developer.android.com/studio#command-line-tools-only>.
  2. Descomprímelas así (la carpeta `latest` es obligatoria):
     ```
     ~/Android/Sdk/cmdline-tools/latest/bin/sdkmanager
     ```
     En Windows: `C:\Users\TU_USUARIO\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat`.
  3. Define la variable de entorno `ANDROID_HOME` apuntando a esa carpeta `Sdk` y añade `platform-tools` al `PATH` (ahí está `adb`).
  4. Instala lo necesario:
     ```
     sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
     sdkmanager --licenses
     ```

## 2. Compilar

Desde la carpeta del proyecto, en la terminal de VS Code:

```
./gradlew assembleDebug        # Linux / macOS
gradlew.bat assembleDebug      # Windows
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

### O descárgalo ya compilado de GitHub

No hace falta compilar en tu ordenador: cada vez que se actualiza `main`, GitHub compila la app y la publica en la release **ultima**. Descarga directa:

**<https://github.com/antonidev0/app-frezzer/releases/latest/download/frezzer.apk>**

Todos los APK, los de GitHub y los que compiles tú, llevan la misma firma (`app/debug.jks`), así que puedes instalar uno encima de otro sin desinstalar la app.

## 3. Instalar en el móvil

Descarga [frezzer.apk](https://github.com/antonidev0/app-frezzer/releases/latest/download/frezzer.apk) en el móvil y ábrelo. Si te lo pide, permite *instalar apps desconocidas* para el navegador o el gestor de archivos.

Si lo bajas desde la pestaña *Actions*, viene dentro de un `.zip`: descomprímelo primero. Con el móvil conectado al ordenador, también puedes usar `adb install -r frezzer.apk`.

## 4. Activar Shizuku (sin ordenador)

1. Instala **Shizuku** desde Google Play o desde <https://github.com/RikkaApps/Shizuku/releases>.
2. Activa las opciones de desarrollador: *Ajustes > Información del teléfono* y toca 7 veces *Número de compilación*.
3. Conéctate a una red **Wi-Fi**. Luego, en *Ajustes > Sistema > Opciones de desarrollador*, activa **Depuración inalámbrica**.
4. Abre Shizuku y elige *Iniciar mediante depuración inalámbrica > Emparejamiento*. Shizuku pondrá una notificación.
5. Vuelve a *Depuración inalámbrica* y toca *Vincular dispositivo con código de vinculación*. Escribe el código en la notificación de Shizuku.
6. En Shizuku, pulsa **Iniciar**.
7. Abre Frezzer, pulsa **Dar permiso a Frezzer** y elige *Permitir siempre*.

**Después de cada reinicio** del móvil, Shizuku se apaga: ábrelo y pulsa *Iniciar* otra vez. Ya no hace falta emparejarlo de nuevo. Mientras Shizuku está apagado, las apps que congelaste **siguen congeladas**; solo necesitas Shizuku para congelar o descongelar.

Si tienes ordenador, también puedes iniciarlo por USB con el comando que muestra Shizuku en *Iniciar mediante un ordenador conectado*.

## 5. Usar la app

- Toca una app (o su interruptor) para **congelarla** ❄. Vuelve a tocarla para descongelarla.
- Una app congelada desaparece del cajón de apps, no se puede abrir y no se ejecuta en segundo plano. Para abrirla, descongélala primero.
- Las congeladas aparecen arriba de la lista.
- *Mostrar todas las apps del sistema* enseña también los servicios internos sin icono.
- Menú ⋮ > **Descongelar todas**.
- El título indica qué método se está usando: *Shizuku* o *Device Owner*.
- Hay apps **protegidas** que no se pueden congelar porque dejarías el móvil inservible o sin forma de deshacerlo: Ajustes, la interfaz del sistema, tu launcher, tu teclado, el teléfono, el instalador de apps, Shizuku y la propia Frezzer. Todas las demás, también las del sistema, se pueden congelar.

## 6. Si algo falla

- *"Shizuku no está activo"*: abre Shizuku y pulsa *Iniciar*. Esto pasa siempre después de reiniciar el móvil.
- **Apps del sistema**: marca *Mostrar todas las apps del sistema* para ver también las que no tienen icono, como los servicios de Xiaomi. Si el móvil no deja desactivar una app del sistema (pasa mucho en Xiaomi/HyperOS), Frezzer usa un plan B: la quita solo para tu usuario con `pm uninstall -k --user 0`. El APK sigue en el sistema y tus datos se conservan, así que al descongelarla vuelve tal cual. Si también falla, la app muestra el error exacto de Android.
- Congelar apps del sistema puede romper funciones del móvil. Si algo deja de ir bien, descongela lo último que congelaste o usa *Descongelar todas*.
- Si desinstalas Frezzer, las apps congeladas siguen congeladas. Para recuperarlas sin Frezzer, con el ordenador: `adb shell pm enable NOMBRE.DEL.PAQUETE` o `adb shell cmd package install-existing NOMBRE.DEL.PAQUETE`.
- **Xiaomi / Redmi / POCO**: en *Opciones de desarrollador*, activa también *Depuración USB (ajustes de seguridad)*.

## 7. Opcional: modo Device Owner

Es una alternativa a Shizuku que no necesita reactivarse tras reiniciar. A cambio, hay que **quitar todas las cuentas del móvil** durante la activación. Si usas Shizuku, sáltate esta sección y la 8.

Android solo deja poner un Device Owner si **no hay ninguna cuenta** en el móvil.

1. Ve a *Ajustes > Cuentas* (o *Contraseñas y cuentas*) y **elimina todas las cuentas**: Google, Samsung, Xiaomi, WhatsApp Business, etc. Tus datos siguen en la nube; las volverás a añadir enseguida.
   - Si tienes varios usuarios o un perfil de trabajo / "Carpeta segura" / "Segundo espacio", también hay que quitarlos.
2. Ejecuta:
   ```
   adb shell dpm set-device-owner dev.antoni.frezzer/.AdminReceiver
   ```
   Debe responder `Success: Device owner set to package ...`.
3. Vuelve a añadir tus cuentas en Ajustes.
4. Abre Frezzer.

### Errores habituales

| Mensaje | Solución |
| --- | --- |
| `Not allowed to set the device owner because there are already some accounts on the device` | Queda alguna cuenta. Compruébalo con `adb shell dumpsys account` y elimínala. |
| `Not allowed to set the device owner because there are already several users on the device` | Borra los usuarios extra, el perfil de trabajo o la carpeta segura. |
| `Unknown admin` | La app no está instalada o el nombre está mal escrito. |
| En Xiaomi: `SecurityException` | Activa también *Depuración USB (ajustes de seguridad)* en las opciones de desarrollador. |

## 8. Quitar Frezzer como Device Owner

Mientras Frezzer sea Device Owner **no se puede desinstalar**. Para quitarla:

1. Abre Frezzer y en el menú ⋮ elige **Quitar Device Owner**. Esto descongela todo primero.
2. Ya puedes desinstalarla con normalidad (`adb uninstall dev.antoni.frezzer`).

**Importante:** quita siempre el Device Owner desde la propia app. Si lo quitas con apps congeladas, esas apps se quedan ocultas, y la forma de recuperarlas es volver a poner Frezzer como Device Owner y descongelarlas.

## Estructura del código

```
app/src/main/java/dev/antoni/frezzer/
├── AdminReceiver.kt   # el receptor que Android registra como Device Owner
├── Freezer.kt         # congelar / descongelar / listar apps / apps protegidas
├── ShizukuShell.kt    # ejecutar comandos "pm" a través de Shizuku
└── MainActivity.kt    # la pantalla: buscador, lista e interruptores
```
