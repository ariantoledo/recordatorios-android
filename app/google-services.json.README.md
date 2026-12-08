# google-services.json

Este archivo lo descarga cada persona desde su propio proyecto de Firebase
(Configuración del proyecto > Tus apps > Android) y se copia en esta carpeta (`app/`).
Debe incluir las dos apps: `com.teclab.recordatorios` (prod) y `com.teclab.recordatorios.dev` (dev).
No contiene claves privadas, pero identifica el proyecto; la seguridad real la dan las reglas de Firestore.
