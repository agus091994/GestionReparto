/** Día local en formato AAAA-MM-DD. */
export const hoy = () => new Date().toLocaleDateString('sv-SE');
export const manana = () => {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  return d.toLocaleDateString('sv-SE');
};
export const inicioDeMes = () => hoy().slice(0, 8) + '01';
