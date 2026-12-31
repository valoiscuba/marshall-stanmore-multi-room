#!/usr/bin/env python3
"""Control por WiFi del Marshall Stanmore Multi-Room (API FSAPI). Sin dependencias.

  python3 marshall.py buscar
  python3 marshall.py estado IP
  python3 marshall.py aux IP                  activa AUX, igual que el boton de la app
  python3 marshall.py toque IP                un solo toque de volumen, para probar
  python3 marshall.py vigilar IP              solo mira y anota cambios; no toca nada
  python3 marshall.py mantener IP             mueve el volumen +1/-1 cada 5 minutos
  python3 marshall.py mantener IP --revivir   ademas lo reenciende si se duerme solo (max. 3)
"""
import argparse
import concurrent.futures
import datetime
import pathlib
import socket
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

# Red local: nunca pasar por un proxy.
HTTP = urllib.request.build_opener(urllib.request.ProxyHandler({}))
LOG = pathlib.Path(__file__).with_name("marshall.log")
VIGILADOS = {
    "encendido": "sys.power",
    "fuente": "sys.mode",
    "volumen": "sys.audio.volume",
    "mute": "sys.audio.mute",
    "reproduccion": "play.status",
}
INFO = {
    "nombre": "sys.info.friendlyName",
    "version": "sys.info.version",
    "pasos de volumen": "sys.caps.volumeSteps",
    "temporizador de apagado": "sys.sleep",
}


REPRODUCCION = ["parado", "cargando", "sonando", "pausa", "recargando", "error", "detenido", "error"]


class ErrorAltavoz(Exception):
    pass


class Altavoz:
    def __init__(self, host, pin="1234"):
        self.host, self.pin = host, pin
        self.base = None
        self._modos = None

    def _abrir(self, url):
        try:
            with HTTP.open(url, timeout=5) as r:
                return ET.fromstring(r.read())
        except (OSError, ET.ParseError) as e:
            raise ErrorAltavoz(f"sin respuesta valida de {self.host}: {e}") from e

    def _pedir(self, op, nodo, **extra):
        if self.base is None:
            url = self._abrir(f"http://{self.host}/device").findtext("webfsapi")
            if not url:
                raise ErrorAltavoz(f"{self.host} no es un altavoz FSAPI")
            self.base = url.strip().rstrip("/")
        q = urllib.parse.urlencode({"pin": self.pin, **extra})
        raiz = self._abrir(f"{self.base}/{op}/netRemote.{nodo}?{q}")
        estado = raiz.findtext("status")
        if estado != "FS_OK":
            raise ErrorAltavoz(f"{nodo}: {estado}")
        return raiz

    def leer(self, nodo):
        valor = self._pedir("GET", nodo).find("value")
        return "".join(valor.itertext()).strip() if valor is not None else ""

    def modos(self):
        """Fuentes que ofrece el altavoz: {clave: id}, p. ej. AUXIN, Bluetooth, Standby."""
        if self._modos is None:
            raiz = self._pedir("LIST_GET_NEXT", "sys.caps.validModes/-1", maxItems=50)
            self._modos = {
                item.get("key"): "".join(campo.itertext()).strip()
                for item in raiz.iter("item")
                for campo in item.iter("field") if campo.get("name") == "id"
            }
        return self._modos

    def activar_aux(self):
        clave = next((k for k, v in self.modos().items() if v == "AUXIN"), None)
        if clave is None:
            raise ErrorAltavoz("el altavoz no ofrece la fuente AUXIN")
        self.despertar(clave)

    def despertar(self, clave_modo):
        try:
            encendido = self.leer("sys.power")
        except ErrorAltavoz:
            encendido = "?"
        if encendido == "0":
            self.poner("sys.power", 1)
            time.sleep(2)
        self.poner("sys.mode", clave_modo)

    def poner(self, nodo, valor):
        self._pedir("SET", nodo, value=valor)

    def estado(self):
        """Un nodo que este modelo no tenga sale como '?'; sin conexion, lanza error."""
        self.leer("sys.audio.volume")
        datos = {}
        for nombre, nodo in VIGILADOS.items():
            try:
                datos[nombre] = self.leer(nodo)
            except ErrorAltavoz:
                datos[nombre] = "?"
        try:
            datos["fuente"] = self.modos().get(datos["fuente"], datos["fuente"])
        except ErrorAltavoz:
            pass
        if datos["reproduccion"].isdigit() and int(datos["reproduccion"]) < len(REPRODUCCION):
            datos["reproduccion"] = REPRODUCCION[int(datos["reproduccion"])]
        return datos

    def toque(self):
        """Imita girar la rueda: un paso arriba y vuelta (al reves si esta al maximo)."""
        volumen = int(self.leer("sys.audio.volume"))
        maximo = int(self.leer("sys.caps.volumeSteps")) - 1
        otro = volumen + 1 if volumen < maximo else volumen - 1
        self.poner("sys.audio.volume", otro)
        time.sleep(0.5)
        # Si alguien movio la rueda mientras tanto, respetarlo.
        if int(self.leer("sys.audio.volume")) == otro:
            self.poner("sys.audio.volume", volumen)


def anotar(texto):
    linea = f"{datetime.datetime.now():%Y-%m-%d %H:%M:%S}  {texto}"
    print(linea, flush=True)
    with LOG.open("a", encoding="utf-8") as f:
        f.write(linea + "\n")


def despierto(estado):
    # En esta gama el reposo puede verse como apagado o como la fuente "Standby".
    return estado["encendido"] != "0" and estado["fuente"] != "Standby"


def buscar_ssdp():
    """Misma busqueda que hacia la app de Marshall."""
    ips = set()
    msg = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n"
           "MX: 2\r\nST: urn:schemas-frontier-silicon-com:undok:fsapi:1\r\n\r\n").encode()
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.settimeout(3)
        try:
            for _ in range(3):
                s.sendto(msg, ("239.255.255.250", 1900))
            while True:
                datos, (ip, _) = s.recvfrom(4096)
                if b"frontier-silicon" in datos:
                    ips.add(ip)
        except OSError:
            return ips


def encontrar():
    """IPs de los altavoces de la red de este equipo."""
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.connect(("192.0.2.1", 9))  # no envia nada; solo elige la interfaz
        mia = s.getsockname()[0]
    red = mia.rsplit(".", 1)[0]

    def probar(ip):
        try:
            return ip, HTTP.open(f"http://{ip}/device", timeout=2.5).read(2000)
        except Exception:
            return ip, b""

    with concurrent.futures.ThreadPoolExecutor(64) as ex:
        ssdp = ex.submit(buscar_ssdp)
        # 172.24.0.1: el altavoz en modo configuracion, conectado a su propia WiFi.
        candidatas = [f"{red}.{i}" for i in range(1, 255)] + ["172.24.0.1"]
        ips = {ip for ip, r in ex.map(probar, candidatas) if b"<netRemote" in r}
        ips |= ssdp.result()
    return sorted(ips)


def buscar():
    print("\n".join(encontrar()) or "Ningun altavoz en esta red. Esta encendido y en esta WiFi?")


def seguir(a, cada, toque_min=None, revivir=False):
    anterior, ultimo_toque, revividos, fuente = None, time.monotonic(), 0, None
    anotar("--- inicio ---")
    while True:
        try:
            actual = a.estado()
            if anterior is None:
                anotar(f"estado: {actual}")
            else:
                for k, v in actual.items():
                    if v != anterior.get(k):
                        anotar(f"{k}: {anterior.get(k)} -> {v}")
            if despierto(actual) and actual["fuente"] != "?":
                fuente = a.leer("sys.mode")
            se_durmio = bool(anterior) and despierto(anterior) and not despierto(actual)
            if se_durmio:
                anotar("se ha dormido")
            if se_durmio and revivir and fuente is not None and revividos < 3:
                revividos += 1
                a.despertar(fuente)
                anotar(f"despertado ({revividos}/3)")
                actual = a.estado()
            if (toque_min and despierto(actual)
                    and time.monotonic() - ultimo_toque >= toque_min * 60):
                ultimo_toque = time.monotonic()
                a.toque()
                anotar("toque de volumen")
            anterior = actual
        except ErrorAltavoz as e:
            if anterior != {}:
                anotar(f"error: {e}")
            anterior = {}
        time.sleep(cada)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("orden", choices=["buscar", "estado", "aux", "toque", "vigilar", "mantener"])
    p.add_argument("ip", nargs="?")
    p.add_argument("--pin", default="1234")
    p.add_argument("--cada", type=float, default=5, help="segundos entre lecturas")
    p.add_argument("--minutos", type=float, default=5, help="minutos entre toques")
    p.add_argument("--revivir", action="store_true")
    o = p.parse_args()
    if o.orden == "buscar":
        return buscar()
    if not o.ip:
        p.error("falta la IP del altavoz")
    a = Altavoz(o.ip, o.pin)
    try:
        if o.orden == "estado":
            for k, v in a.estado().items():
                print(f"{k}: {v}")
            for k, nodo in INFO.items():
                try:
                    print(f"{k}: {a.leer(nodo)}")
                except ErrorAltavoz as e:
                    print(f"{k}: ? ({e})")
            print("fuentes:", ", ".join(a.modos().values()))
        elif o.orden == "aux":
            a.activar_aux()
            print("AUX activado.")
        elif o.orden == "toque":
            a.toque()
            print("Toque enviado.")
        else:
            mantener = o.orden == "mantener"
            seguir(a, o.cada, o.minutos if mantener else None, mantener and o.revivir)
    except ErrorAltavoz as e:
        sys.exit(f"Error: {e}")
    except KeyboardInterrupt:
        print("\nParado.")


if __name__ == "__main__":
    main()
