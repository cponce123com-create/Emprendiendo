const test = require('node:test');
const assert = require('node:assert/strict');
const { saldo, calcularCierre } = require('../dist/calculos.js');
test('pagos parciales y pago completo', () => {
  assert.equal(saldo(1000, [200, 300]), 500);
  assert.equal(saldo(1000, [200, 800]), 0);
  assert.throws(() => saldo(1000, [1100]));
  assert.throws(() => saldo(1000, [-1]));
});
test('conteo descuenta fiados, mermas y regalos una sola vez', () => {
  assert.deepEqual(calcularCierre({inicial:100, entradas:0, restante:20, fiados:10, mermas:2, regalos:0, precioCentimos:250}), {unidadesContadoEstimadas:68, importeEstimadoCentimos:17000});
});
test('rechaza conteos imposibles y cifras inseguras', () => {
  assert.throws(() => calcularCierre({inicial:3, entradas:0, restante:2, fiados:2, mermas:0, regalos:0, precioCentimos:250}));
  assert.throws(() => calcularCierre({inicial:1, entradas:0, restante:0, fiados:0, mermas:0, regalos:0, precioCentimos:0.5}));
});
