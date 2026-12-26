// CaptionElement.ts
// The title of a chart, with the legend next to it, or below it in a narrow window.
//
// Copyright (C) 2025-2026 Abdalla Bushnaq – Apache License 2.0

import {ColorUtils} from './ColorUtils.js';
import {FontMetrics} from './FontMetrics.js';
import {FontSpec} from './FontSpec.js';
import {SvgUtils} from './SvgUtils.js';
import {Theme} from './theme/Theme.js';

/** One entry of a legend. */
export interface LegendItem {
    name: string;
    /** person: colored dot, sprint: small bar, lines: two lines, line: one dashed line. */
    kind: 'person' | 'sprint' | 'lines' | 'line';
    color: number | null;
    borderColor?: number | null;
}

const ROW_HEIGHT = 20;
const PADDING = 12;
const MARK_WIDTH = 18;
const MARK_GAP = 6;
const ITEM_GAP = 18;

export class CaptionElement {
    legend: LegendItem[] = [];
    readonly x = 3;
    readonly y = 0;
    private chartWidth = 0;
    private rows: { item: LegendItem; x: number }[][] = [];
    private readonly font = new FontSpec(FontSpec.SANS_SERIF, 16, '600');
    private readonly legendFont = new FontSpec(FontSpec.SANS_SERIF, 12, FontSpec.PLAIN);
    private readonly titleWidth: number;
    private readonly legendMetrics = new FontMetrics(this.legendFont);

    constructor(private readonly title: string | null, private readonly theme: Theme) {
        this.titleWidth = title ? new FontMetrics(this.font).stringWidth(title) : 0;
    }

    get width(): number {
        return this.chartWidth;
    }

    set width(width: number) {
        this.chartWidth = width;
        this.layout();
    }

    get height(): number {
        if (!this.title && !this.legend.length)
            return 0;
        return Math.max(1, this.rows.length + (this.isLegendBelow() ? 1 : 0)) * ROW_HEIGHT + PADDING;
    }

    draw(svg: SVGElement): void {
        if (this.title)
            svg.appendChild(SvgUtils.createText(this.x, this.y + 18, this.title, {
                class: 'chart-title',
                fill: ColorUtils.intToHex(this.theme.chartTheme.captionTextColor),
                ...SvgUtils.createFontSpecAttribute(this.font),
            }));
        const group = SvgUtils.createGroup({class: 'chart-legend'});
        const firstRow = this.isLegendBelow() ? 1 : 0;
        this.rows.forEach((row, index) => {
            const y = this.y + (index + firstRow) * ROW_HEIGHT + 13;
            for (const {item, x} of row) {
                this.drawMark(group, item, x, y);
                group.appendChild(SvgUtils.createText(x + MARK_WIDTH + MARK_GAP, y + 4, item.name, {
                    fill: ColorUtils.intToHex(this.theme.burndownTheme.tickTextColor),
                    ...SvgUtils.createFontSpecAttribute(this.legendFont),
                }));
            }
        });
        svg.appendChild(group);
    }

    private drawMark(group: SVGElement, item: LegendItem, x: number, y: number): void {
        const color = ColorUtils.intToHex(item.color);
        switch (item.kind) {
            case 'person':
                group.appendChild(SvgUtils.createCircle(x + MARK_WIDTH - 6, y, 6, {fill: color}));
                break;
            case 'sprint':
                group.appendChild(SvgUtils.createRect(x, y - 5, MARK_WIDTH, 10, {
                    fill: color, stroke: ColorUtils.intToHex(item.borderColor ?? item.color), rx: 3,
                }));
                break;
            case 'lines':
                for (const lineY of [y - 5, y + 5])
                    group.appendChild(SvgUtils.createLine(x, lineY, x + MARK_WIDTH, lineY, {stroke: color, 'stroke-width': 2}));
                break;
            default:
                group.appendChild(SvgUtils.createLine(x, y, x + MARK_WIDTH, y, {
                    stroke: color, 'stroke-width': 2, 'stroke-dasharray': '4 3',
                }));
        }
    }

    private getItemWidth(item: LegendItem): number {
        return MARK_WIDTH + MARK_GAP + this.legendMetrics.stringWidth(item.name);
    }

    private getLegendWidth(): number {
        return this.legend.reduce((sum, item) => sum + this.getItemWidth(item) + ITEM_GAP, -ITEM_GAP);
    }

    private isLegendBelow(): boolean {
        return this.legend.length > 0 && !!this.title
            && this.titleWidth + ITEM_GAP * 2 + this.getLegendWidth() > this.chartWidth - this.x - 4;
    }

    private layout(): void {
        this.rows = [];
        if (!this.legend.length)
            return;
        if (!this.isLegendBelow()) {
            let x = this.chartWidth - 4 - this.getLegendWidth();
            this.rows.push(this.legend.map(item => {
                const entry = {item, x};
                x += this.getItemWidth(item) + ITEM_GAP;
                return entry;
            }));
            return;
        }
        let x = this.x;
        let row: { item: LegendItem; x: number }[] = [];
        for (const item of this.legend) {
            const width = this.getItemWidth(item);
            if (row.length && x + width > this.chartWidth - 4) {
                this.rows.push(row);
                row = [];
                x = this.x;
            }
            row.push({item, x});
            x += width + ITEM_GAP;
        }
        this.rows.push(row);
    }
}
