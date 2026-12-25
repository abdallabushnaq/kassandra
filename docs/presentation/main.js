'use strict';

const DATA = window.KASSANDRA_DATA;
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
const sections = [...document.querySelectorAll('main > section')];

// ---- Charts -------------------------------------------------------------------------------------------------------

const MIN_CHART_WIDTH = 760; // Same value as in style.css. Narrow screens scroll the chart sideways.
const charts = new Map();
let replaying = false;

// While the page replays a sprint, the chart must not take the keyboard focus on every day.
const nativeFocus = SVGElement.prototype.focus;
SVGElement.prototype.focus = function (options) {
    if (!replaying) nativeFocus.call(this, {preventScroll: true, ...options});
};

const viewKey = id => `kassandra.chart.${id}.view`;

/** Stores a view that shows the whole sprint. The chart reads it when it starts. */
function fitView(box, meta) {
    const width = Math.max(MIN_CHART_WIDTH, box.clientWidth);
    const scale = Math.max(.8, Math.min(1.1, width / 1350));
    const day = Math.max(9, Math.min(30, width / (meta.totalDays + 8)));
    // The guardrails chapter shows only the burndown, which is the upper half of the chart.
    if (box.classList.contains('rails')) box.style.height = `${412 * scale}px`;
    try {
        localStorage.setItem(viewKey(box.id), JSON.stringify({dayWidth: day / scale, scrollOffset: 0, scrollYOffset: 0, visualScale: scale}));
    } catch { /* The chart then uses its own default view. */ }
}

function showChart(box, keepView) {
    stopReplay(box.id);
    charts.get(box.id)?.destroy();
    if ('overview' in box.dataset) return showOverview(box);
    const {sprint, scenario} = box.dataset;
    const data = DATA[sprint][scenario].chart;
    if (!keepView) fitView(box, data.meta);
    charts.set(box.id, window.createGanttBurndownChart(box, structuredClone(data), {containerId: box.id}));
}

/** Shows the chart of all sprints. Below 8 pixels a day it would hide the dates and the status of the sprints. */
function showOverview(box) {
    const data = DATA.overview;
    const days = (new Date(data.meta.chartEnd) - new Date(data.meta.chartStart)) / 86400000;
    let view = box.querySelector('.overview');
    if (!view) {
        view = document.createElement('div');
        view.className = 'overview';
        // The menu of this chart opens pages of the server.
        view.addEventListener('contextmenu', event => event.stopImmediatePropagation());
        box.append(view);
    }
    try {
        localStorage.setItem(viewKey(box.id), JSON.stringify({dayWidth: Math.max(8, view.clientWidth / (days + 4)), scrollOffset: 0, scrollYOffset: 0, visualScale: 1}));
    } catch { /* The chart then uses its own default view. */ }
    charts.set(box.id, window.createSprintsOverviewChart(view, structuredClone(data), {containerId: box.id}));
}

const sliderOf = id => document.querySelector(`#${id} [data-replay-slider]`);
const timers = new Map();

function stopReplay(id) {
    clearInterval(timers.get(id));
    timers.delete(id);
    replaying = timers.size > 0;
}

/** Moves the replay slider of the chart from the first day until now. */
function replay(id) {
    stopReplay(id);
    if (!sliderOf(id)) return;
    const press = key => {
        replaying = true;
        sliderOf(id)?.dispatchEvent(new KeyboardEvent('keydown', {key, bubbles: true, cancelable: true}));
    };
    press('Home');
    timers.set(id, setInterval(() => {
        const slider = sliderOf(id);
        if (!slider || Number(slider.getAttribute('aria-valuenow')) >= Number(slider.getAttribute('aria-valuemax')))
            return void requestAnimationFrame(() => stopReplay(id));
        press('ArrowRight');
    }, 170));
}

function zoom(id, direction) {
    const view = document.querySelector(`#${id} :is(.gantt-inspection-viewport, .overview)`);
    const box = view.getBoundingClientRect();
    for (let i = 0; i < 3; i++)
        view.dispatchEvent(new WheelEvent('wheel', {
            deltaY: -direction, shiftKey: true, bubbles: true, cancelable: true,
            clientX: box.left + box.width / 2, clientY: box.top + 80,
        }));
}

function openTask(id) {
    const {sprint, scenario} = document.getElementById(id).dataset;
    const task = DATA[sprint][scenario].chart.tasks.findLast(t => t.assignedUserName && t.progress > 0 && t.predecessors?.some(p => p.visible));
    document.querySelector(`#${id} [data-task-id="${task?.id}"]`)?.dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter', bubbles: true, cancelable: true}));
}

for (const button of document.querySelectorAll('[data-action]')) {
    const id = button.dataset.chart;
    button.addEventListener('click', () => ({
        replay: () => replay(id),
        task: () => openTask(id),
        in: () => zoom(id, 1),
        out: () => zoom(id, -1),
        reset: () => showChart(document.getElementById(id)),
    })[button.dataset.action]());
}

const chartWatcher = new IntersectionObserver(entries => {
    for (const {isIntersecting, target} of entries) {
        if (!isIntersecting) continue;
        chartWatcher.unobserve(target);
        showChart(target);
        if (target.id === 'chart-hero' && !calm) setTimeout(() => replay(target.id), 900);
    }
}, {rootMargin: '400px'});
document.querySelectorAll('.chart').forEach(box => {
    chartWatcher.observe(box);
    box.addEventListener('pointerdown', () => stopReplay(box.id), true);
});

let width = innerWidth;
let resizeTimer;
addEventListener('resize', () => {
    clearTimeout(resizeTimer);
    resizeTimer = setTimeout(() => {
        if (innerWidth === width) return;
        width = innerWidth;
        for (const id of charts.keys()) showChart(document.getElementById(id));
    }, 250);
});

// ---- Simulations --------------------------------------------------------------------------------------------------

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
const readableDate = text => {
    const [, month, day] = text.split('.').map(Number);
    return `${MONTHS[month - 1]} ${day}`;
};

/** Shortens "2w 02d 06h 10m" to "2 weeks, 2 days". A leading minus means that the sprint is early. */
function readableDelay(text) {
    const part = unit => Number(text.match(new RegExp(`(\\d+)${unit}`))?.[1] ?? 0);
    const words = [[part('w'), 'week'], [part('d'), 'day']].filter(([n]) => n).map(([n, unit]) => `${n} ${unit}${n > 1 ? 's' : ''}`);
    if (!words.length) return 'None';
    return words.join(', ') + (text.startsWith('-') ? ' early' : '');
}

function showNumbers(scenario) {
    const details = DATA.Rome[scenario].details;
    const set = (id, text, late) => {
        const field = document.getElementById(id);
        field.textContent = text;
        field.classList.toggle('late', late);
    };
    const late = details.releaseDateStatus === 'CRITICAL';
    document.getElementById('n-release-label').textContent = details.releaseDateLabel.startsWith('Actual') ? 'Finished on' : 'Forecast release';
    set('n-progress', details.progress, late);
    set('n-release', readableDate(details.releaseDate), late);
    set('n-delay', readableDelay(details.currentScheduleDelay), late);
    set('n-efficiency', details.efficiency.replace(' Person', ''), late);
}

const whatIf = document.getElementById('chart-whatif');
for (const input of document.querySelectorAll('[name=scenario]')) {
    input.checked = input.value === 'observed';
    input.addEventListener('change', () => {
        whatIf.dataset.scenario = input.value;
        showNumbers(input.value);
        showChart(whatIf, true);
    });
}
showNumbers('observed');

// ---- Videos play while they are visible ---------------------------------------------------------------------------

const videoWatcher = new IntersectionObserver(entries => {
    for (const {isIntersecting, target} of entries)
        if (!isIntersecting) target.pause();
        else if (!calm) target.play().catch(() => { /* The visitor can start it with the controls. */ });
}, {threshold: .4});
document.querySelectorAll('video').forEach(video => videoWatcher.observe(video));

// ---- Navigation ---------------------------------------------------------------------------------------------------

const list = document.getElementById('chapters');
const links = sections.map(section => {
    const link = document.createElement('a');
    link.href = '#' + section.id;
    link.textContent = link.title = section.dataset.chapter;
    const item = document.createElement('li');
    item.append(link);
    list.append(item);
    return link;
});
const now = document.querySelector('.now');

function currentIndex() {
    const middle = innerHeight * .45;
    return Math.max(0, sections.findLastIndex(section => section.getBoundingClientRect().top <= middle));
}

function updateTimeline() {
    const index = currentIndex();
    const box = sections[index].getBoundingClientRect();
    const share = Math.max(0, Math.min(1, (innerHeight * .45 - box.top) / box.height));
    links.forEach((link, i) => {
        link.classList.toggle('past', i < index);
        if (i === index) link.setAttribute('aria-current', 'true');
        else link.removeAttribute('aria-current');
    });
    now.style.transform = `translateX(${(index + share) / sections.length * (list.clientWidth - 15)}px)`;
}
addEventListener('scroll', updateTimeline, {passive: true});
addEventListener('resize', updateTimeline);
updateTimeline();

addEventListener('keydown', event => {
    if (event.defaultPrevented || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;
    if (event.target.closest?.('input, video, .chart, pre')) return;
    const step = {ArrowRight: 1, PageDown: 1, ArrowLeft: -1, PageUp: -1}[event.key];
    if (!step) return;
    event.preventDefault();
    const next = sections[Math.max(0, Math.min(sections.length - 1, currentIndex() + step))];
    next.scrollIntoView({behavior: calm ? 'auto' : 'smooth'});
});

document.getElementById('copy').addEventListener('click', async event => {
    const button = event.currentTarget;
    try {
        await navigator.clipboard.writeText(document.getElementById('commands').textContent);
        button.textContent = 'Copied';
    } catch {
        getSelection().selectAllChildren(document.getElementById('commands'));
        button.textContent = 'Press Ctrl+C';
    }
    setTimeout(() => button.textContent = 'Copy', 2000);
});
