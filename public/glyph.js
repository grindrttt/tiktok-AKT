const size = 25;
const digits = ['0755570', '0262227', '0717477', '0717170', '0557111', '0747170', '0747570', '0711222', '0757570', '0757170'];

export function startGlyph(canvas, getState) {
  const ctx = canvas.getContext('2d');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  const step = canvas.width / size;
  let last = 0;
  function draw(time) {
    requestAnimationFrame(draw);
    if (time - last < 42) return;
    last = time;
    const { mode, signal, remaining, total } = getState();
    const phase = motion.matches ? 0 : time / 750;
    const display = String(Math.max(0, remaining ?? 0));
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    for (let y = 0; y < size; y++) {
      for (let x = 0; x < size; x++) {
        const dx = x - 12;
        const dy = y - 12;
        const radius = Math.hypot(dx, dy);
        let lit = radius > 8.2 && radius < 10 && Math.cos(Math.atan2(dy, dx) - phase) > -.35;
        if (mode === 'signal') lit = Math.abs(dy - Math.sin(dx / 3 + phase) * 4) < .8 && Math.abs(dx) < 10;
        if (mode === 'heart') {
          const a = dx / 8;
          const b = -dy / 8;
          lit = (a * a + b * b - 1) ** 3 - a * a * b ** 3 < 0;
        }
        if (remaining !== null) {
          const offset = x - Math.floor((size - (display.length * 4 - 1)) / 2);
          const digit = digits[Number(display[Math.floor(offset / 4)])];
          const col = offset % 4;
          const row = y - 9;
          const angle = (Math.atan2(dx, -dy) + 2 * Math.PI) % (2 * Math.PI);
          lit = (offset >= 0 && col < 3 && digit && (Number(digit[row]) & (4 >> col))) ||
            (radius >= 10 && radius < 11 && angle <= 2 * Math.PI * remaining / total);
        }
        if (signal === 'saved') lit = (dx >= -7 && dx <= 0 && Math.abs(dy - dx - 5) < 1) || (dx > 0 && dx <= 8 && Math.abs(dy + dx - 5) < 1);
        if (signal === 'done') lit = (Math.abs(dx) < 2 && dy >= -8 && dy <= 2) || (Math.abs(dx) < 2 && dy === 6) || (radius > 9.5 && radius < 10.4);
        ctx.fillStyle = lit ? '#ff913e' : '#39261a';
        ctx.beginPath();
        ctx.arc((x + .5) * step, (y + .5) * step, lit ? 3.2 : 1.65, 0, 2 * Math.PI);
        ctx.fill();
      }
    }
  }
  requestAnimationFrame(draw);
}
