#!/usr/bin/env python3
"""Da de alta el Marshall en tu WiFi sin la app, a traves del movil por USB (adb).

El movil debe estar conectado a la WiFi temporal del altavoz (StanmoreBlack...).
La contrasena se pide sin mostrarla, se cifra aqui con la clave publica del altavoz
y no se guarda. Mismos pasos que la app oficial Marshall Multi-Room 1.2.5.
"""
import getpass
import re
import secrets
import subprocess
import sys
import time
import urllib.parse
import xml.etree.ElementTree as ET

import marshall

REGION_EUROPA = 3  # valor por defecto de la app


def adb(orden, limite=25):
    r = subprocess.run(["adb", "shell", orden], capture_output=True, text=True, timeout=limite)
    return r.stdout


def localizar():
    """IP del altavoz: es el otro equipo de la pequena red temporal."""
    m = re.search(r"inet (\d+\.\d+\.\d+)\.(\d+)/(\d+)", adb("ip -4 addr show wlan0"))
    if not m or int(m[3]) < 28:
        sys.exit("El movil no esta en la WiFi temporal del Marshall (StanmoreBlack...).")
    base, yo, bits = m[1], int(m[2]), int(m[3])
    tam = 2 ** (32 - bits)
    red = yo - yo % tam
    for i in range(red + 1, red + tam - 1):
        if i != yo:
            r = adb(f"curl -s -m 3 --interface wlan0 http://{base}.{i}/device")
            url = re.search(r"<webfsapi>(http://[\d.]+(?::\d+)?/[\w/]+)</webfsapi>", r)
            if url:
                return url[1]
    sys.exit("No encuentro el Marshall en su WiFi temporal.")


def pedir(api, op, nodo, comprobar=True, **extra):
    q = urllib.parse.urlencode({"pin": "1234", **extra})
    texto = adb(f"curl -s -m 15 --interface wlan0 '{api}/{op}/netRemote.{nodo}?{q}'")
    try:
        raiz = ET.fromstring(texto)
    except ET.ParseError:
        if comprobar:
            sys.exit(f"El Marshall no respondio a {nodo}.")
        return None
    if raiz.findtext("status") != "FS_OK":
        sys.exit(f"El Marshall rechazo {nodo}: {raiz.findtext('status')}")
    return raiz


def valor(raiz):
    return "".join(raiz.find("value").itertext()).strip()


def cifrar(clave_publica, texto):
    """RSA PKCS#1 v1.5; la clave llega como 'exponente:modulo' en hexadecimal."""
    e, n = (int(x, 16) for x in clave_publica.split(":"))
    k = (n.bit_length() + 7) // 8
    datos = texto.encode()
    relleno = bytes(secrets.randbelow(255) + 1 for _ in range(k - 3 - len(datos)))
    bloque = b"\x00\x02" + relleno + b"\x00" + datos
    return pow(int.from_bytes(bloque, "big"), e, n).to_bytes(k, "big").hex().upper()


def redes(api):
    lista = []
    for item in pedir(api, "LIST_GET_NEXT", "sys.net.wlan.scanList/-1", maxItems=50).iter("item"):
        c = {f.get("name").lower(): "".join(f.itertext()).strip() for f in item.iter("field")}
        nombre = bytes.fromhex(c["ssid"]).decode(errors="replace")
        lista.append((int(c["rssi"]), nombre, item.get("key"), c["privacy"] == "1"))
    return sorted(lista, reverse=True)


def main():
    api = localizar()
    print("Marshall encontrado.\n\nRedes que ve el altavoz (senal):")
    lista = redes(api)
    for i, (senal, nombre, _, _) in enumerate(lista, 1):
        print(f"  {i}. {nombre}  ({senal})")
    if "--ver" in sys.argv:
        return
    eleccion = input("\nNumero de tu WiFi: ").strip()
    if not eleccion.isdigit() or not 1 <= int(eleccion) <= len(lista):
        sys.exit("Numero no valido. No se cambio nada.")
    _, nombre, clave_red, privada = lista[int(eleccion) - 1]
    contrasena = getpass.getpass(f"Contrasena de '{nombre}' (no se vera al escribir): ") if privada else ""
    if privada and not 8 <= len(contrasena.encode()) <= 63:
        sys.exit("Una contrasena WiFi tiene entre 8 y 63 caracteres. No se cambio nada.")

    for _ in range(60):
        if valor(pedir(api, "GET", "sys.rsa.status")) == "1":
            break
        time.sleep(1)
    else:
        sys.exit("El Marshall no preparo su clave de cifrado. No se cambio nada.")
    cifrada = cifrar(valor(pedir(api, "GET", "sys.rsa.publicKey")), contrasena)

    print("Enviando los datos al Marshall...")
    for nodo, v in (
        ("sys.net.wlan.interfaceEnable", 1),
        ("sys.net.keepConnected", 1),
        ("sys.net.wlan.region", REGION_EUROPA),
        ("sys.net.ipConfig.dhcp", 1),
        ("sys.net.wlan.setPassphrase", cifrada),
        ("sys.net.wlan.selectAP", clave_red),
    ):
        pedir(api, "SET", nodo, value=v)
        time.sleep(0.5)
    time.sleep(1)
    # Al aplicar, el altavoz apaga su WiFi: es normal que no llegue respuesta.
    pedir(api, "SET", "sys.net.commitChanges", comprobar=False, value=1)
    print(f"Datos enviados. El Marshall intenta entrar en '{nombre}'.")
    print("Espera un minuto; lo busco en la red de este Mac...")
    for _ in range(10):
        time.sleep(6)
        ips = marshall.encontrar()
        if ips:
            print("\nCONECTADO. IP del Marshall:", ", ".join(ips))
            return
    print("\nTodavia no aparece. Mira si las luces de SOURCE siguen parpadeando:")
    print("si parpadean, la contrasena no valio; si no, puede estar en otra de tus redes.")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print("\nCancelado.")
    except FileNotFoundError:
        sys.exit("No encuentro adb.")
    except subprocess.TimeoutExpired:
        sys.exit("El movil no responde por USB.")
