import { createServer } from 'node:http';

const port = Number(process.env.PORT || 3000);
createServer((req, res) => {
  res.setHeader('Content-Type', 'application/json');
  if (req.method === 'GET' && req.url === '/health') {
    res.writeHead(200).end(JSON.stringify({ status: 'ok' }));
    return;
  }
  res.writeHead(404).end(JSON.stringify({ error: 'Not found' }));
}).listen(port, '0.0.0.0', () => console.log(`API listening on ${port}`));
