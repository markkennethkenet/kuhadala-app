/** Formats centavos as pesos for messages, e.g. 10050 -> "₱100.50". */
export function peso(centavos: number): string {
  const sign = centavos < 0 ? '-' : '';
  const abs = Math.abs(centavos);
  const whole = Math.floor(abs / 100).toLocaleString('en-PH');
  return `${sign}₱${whole}.${String(abs % 100).padStart(2, '0')}`;
}
