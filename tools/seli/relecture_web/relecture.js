/*
 * Page de relecture de Seli : affiche les fiches de data.json, retient les réponses et prépare les messages à envoyer.
 *
 * Il n'y a pas de serveur. Les réponses restent dans le navigateur du relecteur (localStorage), et partent quand il les
 * envoie lui-même par WhatsApp ou par copie.
 *
 * Vocabulaire :
 *   partie  = groupe de fiches (« Montre : réglages »), adresse #p-<id>
 *   fiche   = un écran (id « 12 »), une question (« Q3 ») ou un texte de la fiche Play (« P2 »)
 *   réponse = { verdict: 'good' | 'fix', reasons: [numéros], note: 'texte', editing: true si la fiche est encore ouverte }
 */
(() => {
  'use strict';

  const texts = JSON.parse(document.getElementById('texts').textContent);
  const STORAGE_KEY = 'seli-relecture-web-' + texts.code;
  const FRENCH_REASONS = ['mot faux', 'pas naturel', 'coupé ou mal placé']; // même ordre que texts.reasons
  // Un lien WhatsApp trop long est coupé : au-delà, les réponses partent en plusieurs messages.
  const MAX_ENCODED_MESSAGE = 4000;
  const MAX_LINE = 500;

  const main = document.getElementById('main');
  const hero = document.getElementById('hero');
  const dialog = document.getElementById('send-dialog');

  let parts = [];
  let itemsById = {};
  const images = {}; // nom de la capture → image, rempli quand une partie s'ouvre
  let canStore = true;
  // sent : pour chaque fiche, la réponse telle qu'elle était au dernier envoi. Sert à n'envoyer que le nouveau.
  let state = { answers: {}, sent: {}, firstName: '' };

  // ---------------------------------------------------------------- Réponses

  const answerOf = id => state.answers[id];
  const isAnswered = id => Boolean(answerOf(id)?.verdict);
  const isCollapsed = id => isAnswered(id) && !answerOf(id).editing;
  const isQuestion = item => item.id.startsWith('Q');
  const answeredCount = items => items.filter(item => isAnswered(item.id)).length;

  /** Résumé d'une réponse, pour savoir si elle a changé depuis le dernier envoi. */
  function fingerprint(id) {
    const { verdict, reasons = [], note = '' } = answerOf(id);
    return JSON.stringify([verdict, reasons, note]);
  }

  /** Fiches répondues et pas encore envoyées, ou modifiées depuis. */
  function unsentIds() {
    return Object.keys(itemsById).filter(id => isAnswered(id) && state.sent[id] !== fingerprint(id));
  }

  function save() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      canStore = false; // navigation privée ou stockage refusé : la page marche, mais prévient
    }
    renderBar();
  }

  function restore(keptByHost) {
    try {
      state = { ...state, ...JSON.parse(localStorage.getItem(STORAGE_KEY)) };
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      canStore = false;
    }
    // Après une nouvelle publication, l'hébergeur recharge la page et rend l'état qu'elle avait.
    const keptCount = Object.keys(keptByHost?.answers ?? {}).length;
    if (keptCount > 0 && keptCount >= Object.keys(state.answers).length) state = { ...state, ...keptByHost };
  }

  // ---------------------------------------------------------------- Affichage

  const escapeHtml = value => String(value).replace(/[&<>"']/g, character => `&#${character.charCodeAt(0)};`);
  const french = value => `<span class="french" lang="fr" dir="ltr">${escapeHtml(value)}</span>`;
  const currentPart = () => parts.find(part => `#p-${part.id}` === location.hash);

  function renderBar() {
    const items = Object.values(itemsById);
    const unsent = unsentIds().length;
    document.getElementById('progress').textContent = `${answeredCount(items)} / ${items.length}`;
    document.getElementById('new-answers').textContent = unsent ? `· ${unsent} ${texts.new}` : '';
    document.getElementById('send').innerHTML = escapeHtml(texts.sendAnswers) + french('Envoyer mes réponses');
  }

  function partLink(part, isStart) {
    const done = answeredCount(part.items);
    return `
      <a href="#p-${part.id}">
        ${isStart ? `<span class="start-here">${escapeHtml(texts.startHere)}</span>` : ''}
        <span class="part-heading">
          <h2>${escapeHtml(part.title)}${french(part.french)}</h2>
          <span class="count" dir="ltr">${done} / ${part.items.length}</span>
        </span>
        <span class="track"><i style="width:${(done / part.items.length) * 100}%"></i></span>
      </a>`;
  }

  function renderHome() {
    const isFirstVisit = Object.keys(state.answers).length === 0;
    const steps = texts.steps.map((step, index) =>
      `<li><span class="step-number">${index + 1}</span><span>${escapeHtml(step)}</span></li>`);
    const tips = [...texts.tips, canStore ? texts.savedHere : texts.cannotSave];

    hero.hidden = false;
    main.innerHTML = `
      <ol class="steps">${steps.join('')}</ol>
      <nav class="parts">${parts.map((part, index) => partLink(part, isFirstVisit && index === 0)).join('')}</nav>
      <ul class="tips">${tips.map(tip => `<li>${escapeHtml(tip)}</li>`).join('')}</ul>`;
  }

  function renderPart(part) {
    const nextPart = parts[parts.indexOf(part) + 1];
    const wayOut = nextPart
      ? `<a class="button" href="#p-${nextPart.id}">${escapeHtml(texts.nextPart)} : ${escapeHtml(nextPart.title)}</a>`
      : `<a class="button" href="#start">${escapeHtml(texts.allParts)}</a>`;

    hero.hidden = true;
    main.innerHTML = `
      <a class="back" href="#start">${escapeHtml(texts.allParts)}</a>
      <div class="part-title">
        <h2>${escapeHtml(part.title)}${french(part.french)}</h2>
        <span class="count" id="part-count" dir="ltr"></span>
      </div>
      ${part.items.map(itemHtml).join('')}
      ${wayOut}`;
    renderPartCount(part);
    showImages(part);
  }

  /** Charge les captures de la partie, puis les pose dans les fiches déjà affichées (la place est réservée). */
  async function showImages(part) {
    const missing = part.items.some(item => item.image && !images[item.image]);
    if (!missing) return;
    try {
      Object.assign(images, await loadJson(`images-${part.id}.json`));
    } catch {
      main.insertAdjacentHTML('afterbegin', `<p role="alert">${escapeHtml(texts.loadFailed)}</p>`);
      return;
    }
    for (const element of main.querySelectorAll('img[data-image]:not([src])')) {
      const image = images[element.dataset.image];
      if (image) element.src = image;
    }
  }

  function renderPartCount(part) {
    document.getElementById('part-count').textContent = `${answeredCount(part.items)} / ${part.items.length}`;
  }

  const itemHtml = item => (isCollapsed(item.id) ? collapsedHtml(item) : cardHtml(item));

  /** Fiche traitée : une ligne, avec un bouton pour changer d'avis. */
  function collapsedHtml(item) {
    const { verdict, reasons = [], note } = answerOf(item.id);
    const isGood = verdict === 'good';
    const correction = [...reasons.map(index => texts.reasons[index]), note].filter(Boolean).join(' · ');
    const summary = isGood ? (isQuestion(item) ? texts.questionGood : texts.allGood) : correction || texts.needsFix;
    return `
      <div class="answered ${isGood ? '' : 'corrected'}" id="item-${item.id}">
        <p><b>${isGood ? '✓' : '✎'} ${item.id}</b> <span dir="auto">${escapeHtml(summary)}</span></p>
        <button data-action="edit" data-item="${item.id}">${escapeHtml(texts.edit)}</button>
      </div>`;
  }

  function cardHtml(item) {
    const image = item.image
      ? `<img class="${item.round ? 'round' : ''}" ${images[item.image] ? `src="${escapeHtml(images[item.image])}"` : ''}
           data-image="${escapeHtml(item.image)}" width="${item.width}" height="${item.height}" alt="${escapeHtml(item.title)}">`
      : '';
    return `
      <article class="card ${item.image ? '' : 'without-image'}" id="item-${item.id}">
        ${image}
        <div>
          <h3>${item.id}${isQuestion(item) ? '' : french(item.title)}</h3>
          ${contentHtml(item)}
          ${verdictHtml(item)}
        </div>
      </article>`;
  }

  /** Ce qu'il faut relire : contexte et question, texte de la fiche Play, ou textes de l'écran avec leur sens. */
  function contentHtml(item) {
    if (item.ask) {
      return `<div class="context">${item.lines.map(french).join('')}</div><p class="question">${escapeHtml(item.ask)}</p>`;
    }
    if (item.listing) {
      return `
        <p class="listing" dir="auto">${escapeHtml(item.listing)}</p>
        <details><summary>Français</summary><p class="listing french" lang="fr" dir="ltr">${escapeHtml(item.french)}</p></details>`;
    }
    const pairs = item.pairs.map(([shown, meaning]) =>
      `<dt dir="auto">${escapeHtml(shown)}</dt><dd class="french" lang="fr" dir="ltr">${escapeHtml(meaning)}</dd>`);
    return pairs.length ? `<dl>${pairs.join('')}</dl>` : '';
  }

  function verdictHtml(item) {
    const question = isQuestion(item);
    const isFixing = answerOf(item.id)?.verdict === 'fix';
    const goodLabel = question ? escapeHtml(texts.questionGood) + french('C’est bien écrit') : escapeHtml(texts.allGood) + french('Tout est bon');
    const fixLabel = question ? escapeHtml(texts.questionAnswer) + french('Ma réponse') : escapeHtml(texts.needsFix) + french('À corriger');
    return `
      <div class="button-pair">
        <button class="primary" data-action="good" data-item="${item.id}">${goodLabel}</button>
        <button class="needs-fix" data-action="fix" data-item="${item.id}" aria-pressed="${isFixing}">${fixLabel}</button>
      </div>
      ${isFixing ? correctionHtml(item) : ''}`;
  }

  function correctionHtml(item) {
    const { reasons = [], note = '' } = answerOf(item.id);
    const reasonButtons = texts.reasons.map((label, index) =>
      `<button data-action="reason" data-reason="${index}" data-item="${item.id}" aria-pressed="${reasons.includes(index)}">${escapeHtml(label)}</button>`);
    return `
      <div class="correction">
        ${isQuestion(item) ? '' : `<div class="reasons">${reasonButtons.join('')}</div>`}
        <textarea id="note-${item.id}" data-item="${item.id}" dir="auto" aria-label="${escapeHtml(texts.notePlaceholder)}"
          placeholder="${escapeHtml(texts.notePlaceholder)}">${escapeHtml(note)}</textarea>
        <button class="primary" data-action="done" data-item="${item.id}">${escapeHtml(texts.nextItem)}</button>
      </div>`;
  }

  function renderRoute() {
    const part = currentPart();
    if (part) renderPart(part);
    else renderHome();
  }

  /** Redessine une seule fiche, pour ne pas perdre la position dans la page. */
  function refreshItem(id) {
    document.getElementById(`item-${id}`).outerHTML = itemHtml(itemsById[id]);
    renderPartCount(currentPart());
  }

  function scrollToNextOpenItem(id) {
    const { items } = currentPart();
    const position = items.findIndex(item => item.id === id);
    const nextItem = items.slice(position + 1).find(item => !isCollapsed(item.id));
    if (nextItem) document.getElementById(`item-${nextItem.id}`).scrollIntoView({ block: 'start' });
  }

  // ---------------------------------------------------------------- Actions sur une fiche

  function toggleReason(answer, index) {
    const reasons = answer.reasons ?? [];
    answer.reasons = reasons.includes(index) ? reasons.filter(other => other !== index) : [...reasons, index].sort();
  }

  function onItemClick(event) {
    const button = event.target.closest('[data-action]');
    if (!button) return;
    const { action, item: id, reason } = button.dataset;
    const answer = (state.answers[id] ??= {});

    if (action === 'good') state.answers[id] = { verdict: 'good' };
    if (action === 'fix') Object.assign(answer, { verdict: 'fix', editing: true });
    if (action === 'edit') answer.editing = true;
    if (action === 'reason') toggleReason(answer, Number(reason));
    if (action === 'done') delete answer.editing;
    save();
    refreshItem(id);

    if (action === 'good' || action === 'done') scrollToNextOpenItem(id);
    // La fiche vient d'être redessinée : rendre le focus au bon endroit, pour le clavier et TalkBack.
    if (action === 'fix') document.getElementById(`note-${id}`).focus({ preventScroll: true });
    if (action === 'reason') document.querySelector(`#item-${id} [data-reason="${reason}"]`).focus({ preventScroll: true });
  }

  function onNoteInput(event) {
    const id = event.target.dataset.item;
    if (!id) return;
    answerOf(id).note = event.target.value;
    save();
  }

  // ---------------------------------------------------------------- Messages à envoyer

  /** ['1', '2', '3', '7', 'Q1'] devient « 1-3, 7, Q1 ». */
  function compactIds(ids) {
    const ranges = [];
    for (const id of ids) {
      const [, prefix, digits] = /^(\D*)(\d+)$/.exec(id);
      const number = Number(digits);
      const previous = ranges.at(-1);
      if (previous?.prefix === prefix && previous.last + 1 === number) previous.last = number;
      else ranges.push({ prefix, first: number, last: number });
    }
    return ranges
      .map(({ prefix, first, last }) => (first === last ? `${prefix}${first}` : `${prefix}${first}-${prefix}${last}`))
      .join(', ');
  }

  /** « 12. [mot faux] ma note ». Les raisons sont en français : c'est Daouda qui lit. */
  function correctionLine(id) {
    const { reasons = [], note = '' } = answerOf(id);
    const labels = reasons.map(index => FRENCH_REASONS[index]).join(', ');
    const details = [labels && `[${labels}]`, note.trim()].filter(Boolean).join(' ');
    return `${id}. ${details || 'à corriger'}`;
  }

  function splitIntoMessages(lines) {
    const messages = [[]];
    let length = 0;
    for (const line of lines.flatMap(text => text.match(new RegExp(`[^]{1,${MAX_LINE}}`, 'gu')))) {
      const added = encodeURIComponent(line).length;
      if (length > 0 && length + added > MAX_ENCODED_MESSAGE) {
        messages.push([]);
        length = 0;
      }
      messages.at(-1).push(line);
      length += added;
    }
    return messages;
  }

  function buildMessages() {
    const ids = unsentIds();
    const goodIds = ids.filter(id => answerOf(id).verdict === 'good');
    const fixIds = ids.filter(id => answerOf(id).verdict === 'fix');
    const lines = fixIds.map(correctionLine);
    if (goodIds.length) lines.unshift(`Bon : ${compactIds(goodIds)}`);

    const firstName = state.firstName.trim();
    const heading = ['Seli', `relecture ${texts.code}`, firstName].filter(Boolean).join(' · ');
    return splitIntoMessages(lines).map((messageLines, index, all) => {
      const position = all.length > 1 ? ` (${index + 1}/${all.length})` : '';
      return [heading + position, ...messageLines].join('\n');
    });
  }

  function renderMessages() {
    document.getElementById('messages').innerHTML = buildMessages().map((message, index, all) => `
      <div class="message">
        ${all.length > 1 ? `<p>${escapeHtml(texts.message)} <bdi dir="ltr">${index + 1} / ${all.length}</bdi></p>` : ''}
        <pre dir="auto">${escapeHtml(message)}</pre>
        <div class="button-pair">
          <a class="button primary" target="_blank" rel="noopener"
            href="https://wa.me/?text=${encodeURIComponent(message)}">${escapeHtml(texts.openWhatsApp)}</a>
          <button data-copy="${index}">${escapeHtml(texts.copy)}</button>
        </div>
      </div>`).join('');
  }

  function openSendDialog() {
    const hasAnswers = unsentIds().length > 0;
    const title = `<h2 id="send-title">${escapeHtml(texts.sendAnswers)}</h2>`;
    const closeButton = `<button data-dialog="close">${escapeHtml(texts.close)}</button>`;
    dialog.innerHTML = hasAnswers
      ? `${title}
         <p>${escapeHtml(texts.partialAllowed)}</p>
         <label>${escapeHtml(texts.firstName)}
           <input id="first-name" maxlength="40" autocomplete="given-name" value="${escapeHtml(state.firstName)}">
         </label>
         <div id="messages"></div>
         <p id="copy-result" role="status"></p>
         <div class="button-pair">
           <button class="primary" data-dialog="sent">${escapeHtml(texts.markSent)}${french('C’est envoyé')}</button>
           ${closeButton}
         </div>`
      : `${title}<p>${escapeHtml(texts.nothingNew)}</p>${closeButton}`;
    if (hasAnswers) renderMessages();
    dialog.showModal();
  }

  /** La page ne peut pas savoir si WhatsApp a envoyé le message : c'est le relecteur qui le dit. */
  function markAsSent() {
    for (const id of unsentIds()) state.sent[id] = fingerprint(id);
    save();
    dialog.close();
  }

  async function copyMessage(index) {
    const result = document.getElementById('copy-result');
    try {
      await navigator.clipboard.writeText(buildMessages()[index]);
      result.textContent = texts.copied;
    } catch {
      result.textContent = texts.copyByHand;
    }
  }

  function onDialogClick(event) {
    const button = event.target.closest('button');
    const clickedOutside = event.target === dialog;
    if (clickedOutside || button?.dataset.dialog === 'close') dialog.close();
    else if (button?.dataset.dialog === 'sent') markAsSent();
    else if (button?.dataset.copy) copyMessage(Number(button.dataset.copy));
  }

  function onFirstNameInput(event) {
    if (event.target.id !== 'first-name') return;
    state.firstName = event.target.value;
    save();
    renderMessages();
  }

  // ---------------------------------------------------------------- Démarrage

  async function loadJson(file) {
    const response = await fetch(file);
    if (!response.ok) throw new Error(`${file} : ${response.status}`);
    return response.json();
  }

  async function start(keptByHost) {
    restore(keptByHost);
    try {
      parts = await loadJson('data.json');
    } catch {
      main.innerHTML = `<p role="alert">${escapeHtml(texts.loadFailed)}</p>`;
      return;
    }
    itemsById = Object.fromEntries(parts.flatMap(part => part.items).map(item => [item.id, item]));
    renderBar();
    renderRoute();

    main.addEventListener('click', onItemClick);
    main.addEventListener('input', onNoteInput);
    dialog.addEventListener('click', onDialogClick);
    dialog.addEventListener('input', onFirstNameInput);
    document.getElementById('send').addEventListener('click', openSendDialog);
    addEventListener('hashchange', () => {
      renderRoute();
      scrollTo(0, 0);
    });
  }

  // « claude.hot » n'existe que sur claude.ai : il garde les réponses quand une nouvelle version de la page est publiée.
  const host = window.claude?.hot;
  host?.snapshot?.(() => state);
  if (host?.ready) host.ready(start);
  else start(host?.data);
})();
