export function fechaHoraLima(fecha = new Date()): string {
  const partes = new Intl.DateTimeFormat('es-PE', {
    timeZone: 'America/Lima',
    year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
  }).formatToParts(fecha);
  const datos = Object.fromEntries(partes.map(parte => [parte.type, parte.value]));
  return datos['year'] + '-' + datos['month'] + '-' + datos['day'] + 'T' + datos['hour'] + ':' + datos['minute'];
}

export function fechaActualLima(fecha = new Date()): string {
  return fechaHoraLima(fecha).slice(0, 10);
}
