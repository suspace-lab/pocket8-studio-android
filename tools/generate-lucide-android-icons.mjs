import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import * as Lucide from 'lucide';

const here = path.dirname(fileURLToPath(import.meta.url));
const outputDirectory = path.resolve(here, '../app/src/main/res/drawable');
const icons = {
  arrow_left: Lucide.ArrowLeft,
  audio_waveform: Lucide.AudioWaveform,
  chevron_down: Lucide.ChevronDown,
  chevron_right: Lucide.ChevronRight,
  circle: Lucide.Circle,
  circle_alert: Lucide.CircleAlert,
  circle_check: Lucide.CircleCheck,
  code: Lucide.Code,
  ellipsis: Lucide.Ellipsis,
  ellipsis_vertical: Lucide.EllipsisVertical,
  image: Lucide.Image,
  import: Lucide.Import,
  list_indent_increase: Lucide.ListIndentIncrease,
  loader_circle: Lucide.LoaderCircle,
  map: Lucide.Map,
  music_2: Lucide.Music2,
  pause: Lucide.Pause,
  play: Lucide.Play,
  plus: Lucide.Plus,
  redo_2: Lucide.Redo2,
  rotate_ccw: Lucide.RotateCcw,
  save: Lucide.Save,
  search: Lucide.Search,
  square: Lucide.Square,
  star: Lucide.Star,
  trash_2: Lucide.Trash2,
  undo_2: Lucide.Undo2,
  x: Lucide.X,
};

function number(value, fallback = 0) {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
}

function pointList(value) {
  return String(value).trim().split(/\s+/).map(point => point.split(',').map(Number));
}

function rectanglePath(attributes) {
  const x = number(attributes.x);
  const y = number(attributes.y);
  const width = number(attributes.width);
  const height = number(attributes.height);
  const radius = Math.min(number(attributes.rx, number(attributes.ry)), width / 2, height / 2);
  if (!radius) return `M${x} ${y}H${x + width}V${y + height}H${x}Z`;
  return [
    `M${x + radius} ${y}`,
    `H${x + width - radius}`,
    `Q${x + width} ${y} ${x + width} ${y + radius}`,
    `V${y + height - radius}`,
    `Q${x + width} ${y + height} ${x + width - radius} ${y + height}`,
    `H${x + radius}`,
    `Q${x} ${y + height} ${x} ${y + height - radius}`,
    `V${y + radius}`,
    `Q${x} ${y} ${x + radius} ${y}`,
    'Z',
  ].join('');
}

function ellipsePath(attributes) {
  const cx = number(attributes.cx);
  const cy = number(attributes.cy);
  const rx = number(attributes.rx, number(attributes.r));
  const ry = number(attributes.ry, number(attributes.r));
  return `M${cx - rx} ${cy}A${rx} ${ry} 0 1 0 ${cx + rx} ${cy}A${rx} ${ry} 0 1 0 ${cx - rx} ${cy}`;
}

function pathData([element, attributes]) {
  switch (element) {
    case 'path': return attributes.d;
    case 'line': return `M${attributes.x1} ${attributes.y1}L${attributes.x2} ${attributes.y2}`;
    case 'circle':
    case 'ellipse': return ellipsePath(attributes);
    case 'rect': return rectanglePath(attributes);
    case 'polyline': {
      const points = pointList(attributes.points);
      return points.map((point, index) => `${index ? 'L' : 'M'}${point[0]} ${point[1]}`).join('');
    }
    case 'polygon': {
      const points = pointList(attributes.points);
      return points.map((point, index) => `${index ? 'L' : 'M'}${point[0]} ${point[1]}`).join('') + 'Z';
    }
    default: throw new Error(`Unsupported Lucide SVG element: ${element}`);
  }
}

function vectorXml(name, nodes) {
  if (!Array.isArray(nodes)) throw new Error(`Lucide icon is missing: ${name}`);
  const paths = nodes.map(node => `    <path\n` +
    `        android:fillColor="#00000000"\n` +
    `        android:pathData="${pathData(node)}"\n` +
    `        android:strokeColor="#FFFFFFFF"\n` +
    `        android:strokeLineCap="round"\n` +
    `        android:strokeLineJoin="round"\n` +
    `        android:strokeWidth="2" />`).join('\n');
  return `<?xml version="1.0" encoding="utf-8"?>\n` +
    `<!-- Generated from Lucide ${name}; run npm run build:icons. -->\n` +
    `<vector xmlns:android="http://schemas.android.com/apk/res/android"\n` +
    `    android:width="24dp"\n` +
    `    android:height="24dp"\n` +
    `    android:viewportWidth="24"\n` +
    `    android:viewportHeight="24">\n${paths}\n</vector>\n`;
}

fs.mkdirSync(outputDirectory, {recursive: true});
for (const [name, nodes] of Object.entries(icons)) {
  fs.writeFileSync(path.join(outputDirectory, `ic_lucide_${name}.xml`), vectorXml(name, nodes));
}
