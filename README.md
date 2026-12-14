# ❄ Frezzer

App de Android que **congela** otras apps de tu móvil: desaparecen del cajón de apps, no se pueden abrir y **no se ejecutan ni en segundo plano** (sin notificaciones, alarmas ni trabajos ocultos). Sus datos no se borran: al descongelarlas vuelven tal cual estaban.

Funciona sin root, gracias a que la app se registra como **Device Owner** (administradora del dispositivo) y usa `DevicePolicyManager.setApplicationHidden()`.

> Solo funciona en Android (8.0 o superior). iOS no permite que una app bloquee otras.

---

## 1. Qué necesitas en el ordenador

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

No hace falta el NDK: esta app es 100 % Kotlin.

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

1. En el móvil: *Ajustes > Información del teléfono* y toca 7 veces *Número de compilación* para activar las opciones de desarrollador.
2. En *Ajustes > Sistema > Opciones de desarrollador* activa **Depuración USB**.
3. Conecta el móvil por USB, acepta el aviso de confianza y comprueba que aparece con:
   ```
   adb devices
   ```
4. Instala la app (usa la ruta del APK que hayas descargado o compilado):
   ```
   adb install -r -t frezzer.apk
   ```
   El `-t` es necesario porque la versión de depuración está marcada como *de prueba*, lo que te permite quitar el Device Owner desde el ordenador si algo sale mal (ver sección 6).

## 4. Convertir Frezzer en Device Owner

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

## 5. Usar la app

- Toca una app (o su interruptor) para **congelarla** ❄. Vuelve a tocarla para descongelarla.
- Las congeladas aparecen arriba de la lista.
- *Mostrar todas las apps del sistema* enseña también los servicios internos sin icono.
- Menú ⋮ > **Descongelar todas**.
- Hay apps **protegidas** que no se pueden congelar porque dejarías el móvil inservible: Ajustes, la interfaz del sistema, tu launcher, tu teclado, Servicios de Google Play, el teléfono y la propia Frezzer.

## 6. Quitar Frezzer como Device Owner

Mientras Frezzer sea Device Owner **no se puede desinstalar**. Para quitarla:

1. Abre Frezzer y en el menú ⋮ elige **Quitar Device Owner**. Esto descongela todo primero.
2. Ya puedes desinstalarla con normalidad (`adb uninstall dev.antoni.frezzer`).

Si no puedes abrir la app, desde el ordenador:

```
adb shell dpm remove-active-admin dev.antoni.frezzer/.AdminReceiver
```

Este comando solo funciona con la versión de depuración (la que se instala con `adb install -t`). Antes, si puedes, descongela las apps desde Frezzer: si quitas el Device Owner con apps congeladas, esas apps se quedan ocultas, y la forma segura de recuperarlas es volver a poner Frezzer como Device Owner y descongelarlas.

## Estructura del código

```
app/src/main/java/dev/antoni/frezzer/
├── AdminReceiver.kt   # el receptor que Android registra como Device Owner
├── Freezer.kt         # congelar / descongelar / listar apps / apps protegidas
└── MainActivity.kt    # la pantalla: buscador, lista e interruptores
```

## ¿Y Rust?

Las funciones que congelan apps (`DevicePolicyManager`) solo existen en Java/Kotlin, así que la app es Kotlin. Si más adelante quieres añadir lógica propia en Rust (por ejemplo, horarios de congelación), se puede compilar como librería con `cargo-ndk` y llamarla desde Kotlin por JNI; para eso sí harían falta el NDK y `rustup target add aarch64-linux-android`.
