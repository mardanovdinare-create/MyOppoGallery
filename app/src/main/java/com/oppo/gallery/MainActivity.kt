<!doctype html>
<html lang="ru">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>MyOppoGallery</title>
  <style>
    * { box-sizing: border-box; }
    body {
      font-family: system-ui, -apple-system, sans-serif;
      margin: 0;
      padding: 16px;
      background: #111317;
      color: #f3f4f6;
    }
    .toolbar {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
      margin-bottom: 16px;
    }
    button, label.btn {
      background: #232730;
      color: #fff;
      border: 1px solid #373d4a;
      border-radius: 10px;
      padding: 9px 14px;
      font-size: 14px;
      cursor: pointer;
    }
    button.active, button.primary {
      background: #2563eb;
      border-color: #2563eb;
    }
    button.danger {
      background: #dc2626;
      border-color: #dc2626;
    }
    .grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
      gap: 12px;
    }
    .card {
      background: #1a1d24;
      border: 1px solid #2b303c;
      border-radius: 12px;
      overflow: hidden;
    }
    .preview {
      position: relative;
      height: 140px;
      background: #000;
    }
    .preview img.media,
    .preview video.media {
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: block;
    }
    .logo-badge {
      position: absolute;
      width: 36px;
      height: 36px;
      object-fit: contain;
      pointer-events: none;
    }
    .pos-br { right: 8px; bottom: 8px; }
    .pos-tr { right: 8px; top: 8px; }
    .pos-bl { left: 8px; bottom: 8px; }
    .pos-tl { left: 8px; top: 8px; }
    .meta {
      padding: 10px;
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .name {
      font-size: 13px;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .actions {
      display: flex;
      gap: 6px;
      flex-wrap: wrap;
    }
    .hint {
      color: #94a3b8;
      font-size: 14px;
    }
    dialog {
      background: #1a1d24;
      color: #f3f4f6;
      border: 1px solid #373d4a;
      border-radius: 14px;
      padding: 16px;
      width: min(640px, 94vw);
    }
    dialog::backdrop {
      background: rgba(0, 0, 0, 0.72);
    }
    .stage {
      position: relative;
      background: #000;
      border-radius: 10px;
      overflow: hidden;
      margin-bottom: 12px;
    }
    .stage video {
      width: 100%;
      max-height: 320px;
      display: block;
    }
    .controls {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
      gap: 10px;
      margin-bottom: 12px;
    }
    .controls label {
      display: flex;
      flex-direction: column;
      gap: 4px;
      font-size: 12px;
      color: #cbd5e1;
    }
    input, select {
      background: #101216;
      color: #fff;
      border: 1px solid #373d4a;
      border-radius: 8px;
      padding: 7px;
    }
    [hidden] { display: none !important; }
  </style>
</head>
<body>

  <div class="toolbar">
    <button id="tabGallery" class="active">Галерея (<span id="galleryCount">0</span>)</button>
    <button id="tabTrash">Корзина (<span id="trashCount">0</span>)</button>
    <label class="btn">
      открыть корзину
      <input id="mediaInput" type="file" accept="image/*,video/*" multiple hidden />
    </label>
    <label class="btn">
      Логотип
      <input id="logoInput" type="file" accept="image/*" hidden />
    </label>
    <button id="emptyTrashBtn" class="danger" hidden>Очистить корзину</button>
  </div>

  <div id="grid" class="grid"></div>
  <p id="emptyHint" class="hint"></p>

  <dialog id="editorDialog">
    <h3 style="margin:0 0 12px">Редактор видео</h3>
    <div class="stage">
      <video id="editorVideo" controls playsinline></video>
      <img id="editorLogo" class="logo-badge pos-br" alt="" hidden />
    </div>
    <div class="controls">
      <label>Начало (сек)
        <input id="trimStart" type="number" min="0" step="0.1" value="0" />
      </label>
      <label>Конец (сек)
        <input id="trimEnd" type="number" min="0" step="0.1" value="0" />
      </label>
      <label>Скорость
        <select id="speedSelect">
          <option value="0.5">0.5x</option>
          <option value="1" selected>1x</option>
          <option value="1.5">1.5x</option>
          <option value="2">2x</option>
        </select>
      </label>
      <label>Фильтр
        <select id="filterSelect">
          <option value="none">Обычный</option>
          <option value="grayscale(100%)">Чёрно-белый</option>
          <option value="contrast(125%) saturate(125%)">Яркий</option>
          <option value="sepia(65%)">Тёплый</option>
        </select>
      </label>
      <label>Логотип
        <select id="logoPosSelect">
          <option value="none">Скрыть</option>
          <option value="pos-br" selected>Справа внизу</option>
          <option value="pos-tr">Справа вверху</option>
          <option value="pos-bl">Слева внизу</option>
          <option value="pos-tl">Слева вверху</option>
        </select>
      </label>
    </div>
    <div class="actions">
      <button id="previewTrimBtn">Проверить отрезок</button>
      <button id="saveEditBtn" class="primary">Сохранить</button>
      <button id="exportWebmBtn">Экспорт WebM</button>
      <button id="closeEditorBtn">Закрыть</button>
    </div>
    <p id="exportStatus" class="hint" style="margin:10px 0 0"></p>
  </dialog>

  <script>
    const hasBridge = typeof window.AndroidTrash !== 'undefined';
    let items = [];
    let currentTab = 'gallery';
    let logoUrl = localStorage.getItem('gallery_logo') || '';
    let editingId = null;
    let previewTimer = null;

    const grid = document.getElementById('grid');
    const emptyHint = document.getElementById('emptyHint');
    const tabGallery = document.getElementById('tabGallery');
    const tabTrash = document.getElementById('tabTrash');
    const galleryCount = document.getElementById('galleryCount');
    const trashCount = document.getElementById('trashCount');
    const emptyTrashBtn = document.getElementById('emptyTrashBtn');

    const editorDialog = document.getElementById('editorDialog');
    const editorVideo = document.getElementById('editorVideo');
    const editorLogo = document.getElementById('editorLogo');
    const trimStart = document.getElementById('trimStart');
    const trimEnd = document.getElementById('trimEnd');
    const speedSelect = document.getElementById('speedSelect');
    const filterSelect = document.getElementById('filterSelect');
    const logoPosSelect = document.getElementById('logoPosSelect');
    const exportStatus = document.getElementById('exportStatus');

    document.getElementById('logoInput').onchange = (e) => {
      const file = e.target.files[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        logoUrl = reader.result;
        localStorage.setItem('gallery_logo', logoUrl);
        render();
      };
      reader.readAsDataURL(file);
    };

    document.getElementById('mediaInput').onchange = (e) => {
      for (const file of e.target.files) {
        items.push({
          id: String(Date.now() + Math.random()),
          name: file.name,
          isVideo: file.type.startsWith('video/'),
          url: URL.createObjectURL(file),
          deleted: false,
          edits: { start: 0, end: 0, speed: 1, filter: 'none', logoPos: 'pos-br' }
        });
      }
      e.target.value = '';
      render();
    };

    tabGallery.onclick = () => {
      currentTab = 'gallery';
      render();
    };

    tabTrash.onclick = () => {
      currentTab = 'trash';
      render();
    };

    function getBridgeTrash() {
      if (!hasBridge) return [];
      try {
        return JSON.parse(window.AndroidTrash.getTrashItems() || '[]').map((x) => ({
          id: x.id,
          name: x.name,
          isVideo: Boolean(x.isVideo),
          url: x.trashPath.startsWith('/') ? 'file://' + x.trashPath : x.trashPath,
          deleted: true,
          fromBridge: true,
          edits: { start: 0, end: 0, speed: 1, filter: 'none', logoPos: 'pos-br' }
        }));
      } catch (_) {
        return [];
      }
    }

    function moveToTrash(item) {
      if (hasBridge && item.url && !item.url.startsWith('blob:')) {
        window.AndroidTrash.moveToTrash(item.url, item.name, item.isVideo);
      }
      item.deleted = true;
      render();
    }

    function restoreItem(item) {
      if (item.fromBridge && hasBridge) {
        window.AndroidTrash.restoreItem(item.id);
      } else {
        const found = items.find((x) => x.id === item.id);
        if (found) found.deleted = false;
      }
      render();
    }

    function deleteForever(item) {
      if (item.fromBridge && hasBridge) {
        window.AndroidTrash.deleteForever(item.id);
      } else {
        if (item.url && item.url.startsWith('blob:')) URL.revokeObjectURL(item.url);
        items = items.filter((x) => x.id !== item.id);
      }
      render();
    }

    emptyTrashBtn.onclick = () => {
      if (hasBridge) window.AndroidTrash.emptyTrash();
      items = items.filter((item) => {
        if (item.deleted && item.url && item.url.startsWith('blob:')) {
          URL.revokeObjectURL(item.url);
        }
        return !item.deleted;
      });
      render();
    };

    function applyEditorPreview() {
      editorVideo.style.filter = filterSelect.value;
      editorVideo.playbackRate = Number(speedSelect.value);
      editorLogo.className = 'logo-badge ' + logoPosSelect.value;
      editorLogo.src = logoUrl;
      editorLogo.hidden = !logoUrl || logoPosSelect.value === 'none';
    }

    function openEditor(item) {
      editingId = item.id;
      exportStatus.textContent = '';
      editorVideo.src = item.url;
      trimStart.value = item.edits.start;
      speedSelect.value = String(item.edits.speed);
      filterSelect.value = item.edits.filter;
      logoPosSelect.value = item.edits.logoPos;
      editorVideo.onloadedmetadata = () => {
        const dur = editorVideo.duration.toFixed(1);
        trimStart.max = dur;
        trimEnd.max = dur;
        trimEnd.value = item.edits.end > 0 ? item.edits.end : dur;
        applyEditorPreview();
      };
      editorDialog.showModal();
    }

    [speedSelect, filterSelect, logoPosSelect].forEach((el) => {
      el.addEventListener('change', applyEditorPreview);
    });

    document.getElementById('previewTrimBtn').onclick = () => {
      clearInterval(previewTimer);
      const start = Number(trimStart.value) || 0;
      const end = Number(trimEnd.value) || editorVideo.duration;
      editorVideo.currentTime = start;
      applyEditorPreview();
      editorVideo.play();
      previewTimer = setInterval(() => {
        if (editorVideo.currentTime >= end || editorVideo.paused) {
          editorVideo.pause();
          clearInterval(previewTimer);
        }
      }, 80);
    };

    document.getElementById('saveEditBtn').onclick = () => {
      const found = items.find((x) => x.id === editingId);
      if (found) {
        found.edits = {
          start: Number(trimStart.value) || 0,
          end: Number(trimEnd.value) || 0,
          speed: Number(speedSelect.value) || 1,
          filter: filterSelect.value,
          logoPos: logoPosSelect.value
        };
      }
      clearInterval(previewTimer);
      editorVideo.pause();
      editorDialog.close();
      render();
    };

    document.getElementById('exportWebmBtn').onclick = async () => {
      const start = Number(trimStart.value) || 0;
      const end = Number(trimEnd.value) || editorVideo.duration;
      if (!editorVideo.src || end <= start) {
        exportStatus.textContent = 'Конец отрезка должен быть больше начала.';
        return;
      }
      const canvas = document.createElement('canvas');
      canvas.width = editorVideo.videoWidth || 640;
      canvas.height = editorVideo.videoHeight || 360;
      const ctx = canvas.getContext('2d');
      const logoImg = new Image();
      if (logoUrl && logoPosSelect.value !== 'none') {
        logoImg.src = logoUrl;
        await logoImg.decode().catch(() => {});
      }

      const stream = canvas.captureStream(30);
      const recorder = new MediaRecorder(stream, { mimeType: 'video/webm' });
      const chunks = new Array();
      recorder.ondataavailable = (ev) => {
        if (ev.data.size > 0) chunks.push(ev.data);
      };
      recorder.onstop = () => {
        const blob = new Blob(chunks, { type: 'video/webm' });
        const link = document.createElement('a');
        link.href = URL.createObjectURL(blob);
        link.download = 'edited.webm';
        link.click();
        exportStatus.textContent = 'Готово: файл edited.webm сохранён.';
      };

      exportStatus.textContent = 'Запись отрезка...';
      editorVideo.currentTime = start;
      editorVideo.muted = true;
      await editorVideo.play();
      recorder.start();

      function drawFrame() {
        if (editorVideo.currentTime >= end || editorVideo.ended) {
          editorVideo.pause();
          recorder.stop();
          return;
        }
        ctx.filter = filterSelect.value;
        ctx.drawImage(editorVideo, 0, 0, canvas.width, canvas.height);
        ctx.filter = 'none';
        if (logoImg.complete && logoImg.naturalWidth && logoPosSelect.value !== 'none') {
          const size = Math.round(canvas.width * 0.09);
          const pad = 16;
          const x = logoPosSelect.value.endsWith('r') ? canvas.width - size - pad : pad;
          const y = logoPosSelect.value.startsWith('pos-b') ? canvas.height - size - pad : pad;
          ctx.drawImage(logoImg, x, y, size, size);
        }
        requestAnimationFrame(drawFrame);
      }
      requestAnimationFrame(drawFrame);
    };

    document.getElementById('closeEditorBtn').onclick = () => {
      clearInterval(previewTimer);
      editorVideo.pause();
      editorDialog.close();
    };

    function render() {
      const galleryItems = items.filter((x) => !x.deleted);
      const trashItems = items.filter((x) => x.deleted).concat(getBridgeTrash());
      const inTrash = currentTab === 'trash';
      const visible = inTrash ? trashItems : galleryItems;

      galleryCount.textContent = galleryItems.length;
      trashCount.textContent = trashItems.length;
      tabGallery.classList.toggle('active', !inTrash);
      tabTrash.classList.toggle('active', inTrash);
      emptyTrashBtn.hidden = !inTrash || trashItems.length === 0;
      emptyHint.textContent = visible.length
        ? ''
        : inTrash
        ? 'Корзина пуста.'
        : 'Добавьте фото или видео кнопкой выше.';

      grid.innerHTML = '';
      for (const item of visible) {
        const card = document.createElement('div');
        card.className = 'card';

        const preview = document.createElement('div');
        preview.className = 'preview';
        const media = document.createElement(item.isVideo ? 'video' : 'img');
        media.className = 'media';
        media.src = item.url;
        media.style.filter = item.edits.filter;
        if (item.isVideo) media.muted = true;
        preview.appendChild(media);

        if (logoUrl && item.edits.logoPos !== 'none') {
          const badge = document.createElement('img');
          badge.src = logoUrl;
          badge.className = 'logo-badge ' + item.edits.logoPos;
          preview.appendChild(badge);
        }

        const meta = document.createElement('div');
        meta.className = 'meta';
        const title = document.createElement('div');
        title.className = 'name';
        title.textContent = item.name;
        const actions = document.createElement('div');
        actions.className = 'actions';

        if (!inTrash) {
          if (item.isVideo) {
            const editBtn = document.createElement('button');
            editBtn.textContent = 'Редактор';
            editBtn.onclick = () => openEditor(item);
            actions.appendChild(editBtn);
          }
          const trashBtn = document.createElement('button');
          trashBtn.textContent = 'В корзину';
          trashBtn.onclick = () => moveToTrash(item);
          actions.appendChild(trashBtn);
        } else {
          const restoreBtn = document.createElement('button');
          restoreBtn.textContent = 'Восстановить';
          restoreBtn.onclick = () => restoreItem(item);
          const delBtn = document.createElement('button');
          delBtn.className = 'danger';
          delBtn.textContent = 'Удалить';
          delBtn.onclick = () => deleteForever(item);
          actions.append(restoreBtn, delBtn);
        }

        meta.append(title, actions);
        card.append(preview, meta);
        grid.appendChild(card);
      }
    }
const TRASH_STORE = 'my_gallery_trash';

function getSavedTrash() {
  try {
    return new Set(JSON.parse(localStorage.getItem(TRASH_STORE) || '[]'));
  } catch {
    return new Set();
  }
}

function saveTrash() {
  const ids = items.filter((x) => x.deleted).map((x) => x.id ?? x.name);
  localStorage.setItem(TRASH_STORE, JSON.stringify(ids));
}

const initialTrash = getSavedTrash();
for (const item of items) {
  if (initialTrash.has(item.id ?? item.name)) item.deleted = true;
}

tabGallery.onclick = () => {
  currentTab = 'gallery';
  render();
};

tabTrash.onclick = () => {
  currentTab = 'trash';
  render();
};

function moveToTrash(item) {
  item.deleted = true;
  saveTrash();
  render();
}

function restoreItem(item) {
  item.deleted = false;
  saveTrash();
  render();
}

function deleteForever(item) {
  const i = items.indexOf(item);
  if (i >= 0) items.splice(i, 1);
  saveTrash();
  render();
}

emptyTrashBtn.onclick = () => {
  for (let i = items.length - 1; i >= 0; i--) {
    if (items[i].deleted) items.splice(i, 1);
  }
  saveTrash();
  render();
};

    render();
  </script>
</body>
</html>
