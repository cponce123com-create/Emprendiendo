function enteroNoNegativo(value: number, name: string): void {
  if (!Number.isSafeInteger(value) || value < 0) throw new Error(`${name} debe ser un entero no negativo`);
}
export function saldo(importeCentimos: number, pagosCentimos: number[]): number {
  enteroNoNegativo(importeCentimos, 'importe');
  let total = 0;
  for (const pago of pagosCentimos) {
    enteroNoNegativo(pago, 'pago');
    total += pago;
    if (!Number.isSafeInteger(total) || total > importeCentimos) throw new Error('Los pagos exceden la deuda');
  }
  return importeCentimos - total;
}
export interface Cierre { inicial: number; entradas: number; restante: number; fiados: number; mermas: number; regalos: number; precioCentimos: number }
export function calcularCierre(c: Cierre) {
  for (const [nombre, valor] of Object.entries(c)) enteroNoNegativo(valor, nombre);
  const disponible = c.inicial + c.entradas;
  if (!Number.isSafeInteger(disponible)) throw new Error('Cantidad fuera de rango');
  const estimadas = disponible - c.restante - c.fiados - c.mermas - c.regalos;
  if (estimadas < 0) throw new Error('Las salidas y el restante exceden la cantidad disponible');
  const importeEstimadoCentimos = estimadas * c.precioCentimos;
  if (!Number.isSafeInteger(importeEstimadoCentimos)) throw new Error('Importe fuera de rango');
  return { unidadesContadoEstimadas: estimadas, importeEstimadoCentimos };
}
