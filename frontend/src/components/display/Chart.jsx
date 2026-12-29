import styled from "styled-components";

const Figure = styled.figure`
  display: grid;
  gap: var(--space-md);
  margin: 0;

  figcaption {
    font-size: var(--font-size-subtitle);
    line-height: var(--line-height-subtitle);
    font-weight: var(--font-weight-regular);
    color: var(--color-text-strong);
  }
`;

const Series = styled.ul`
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 3fr) auto;
  gap: var(--space-sm);
  align-items: center;
  padding: 0;
  margin: 0;
  list-style: none;

  li {
    grid-column: 1 / -1;
    display: grid;
    grid-template-columns: subgrid;
    align-items: center;
  }
`;

const Track = styled.span`
  position: relative;
  block-size: var(--space-sm);
  border-radius: var(--radius-full);
  background: var(--color-lavender);

  &::before {
    position: absolute;
    inset-block: 0;
    inset-inline-start: var(--chart-zero);
    content: "";
    border-inline-start: 1px solid var(--color-text-muted);
  }

  &::after {
    position: absolute;
    inset-block: 0;
    inset-inline-start: var(--chart-offset);
    inline-size: var(--chart-length);
    content: "";
    border-radius: var(--radius-full);
    background: var(--color-chart-1);
  }
`;

const Columns = styled.ul`
  display: flex;
  justify-content: space-around;
  gap: var(--space-sm);
  height: var(--layout-chart-height);
  padding: var(--space-md) var(--space-grid) 0;
  margin: 0;
  list-style: none;

  li {
    display: grid;
    grid-template-rows: minmax(0, 1fr) auto;
    justify-items: center;
    gap: var(--space-sm);
    flex: 1;
    min-width: 0;
    color: var(--color-text-caption);
    font-size: var(--font-size-micro);
    white-space: nowrap;
  }
`;

const ColumnTrack = styled.span`
  position: relative;
  width: min(100%, var(--layout-chart-bar-width));
  border-radius: var(--radius-sm) var(--radius-sm) var(--radius-xs)
    var(--radius-xs);
  background: var(--color-chart-track);

  &::after {
    position: absolute;
    inset-inline: 0;
    inset-block-end: var(--chart-offset);
    height: var(--chart-length);
    border-radius: inherit;
    background: var(--gradient-chart);
    content: "";
  }
`;

const ScreenReaderValue = styled.span`
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
`;

const Value = styled.span`
  font-family: var(--font-family-number);
  font-weight: var(--font-weight-semibold);
  font-variant-numeric: tabular-nums;
  text-align: end;
`;

const numberFormat = new Intl.NumberFormat("ko-KR", {
  maximumFractionDigits: 20,
});

export default function Chart({
  title,
  label,
  data,
  variant = "bars",
  maxValue = 0,
  formatValue = (value) => numberFormat.format(value),
  emptyMessage = "표시할 데이터가 없어요.",
}) {
  const entries = data.filter(({ value }) => Number.isFinite(value));
  let min = 0;
  let max = Number.isFinite(maxValue) ? Math.max(0, maxValue) : 0;

  for (const { value } of entries) {
    min = Math.min(min, value);
    max = Math.max(max, value);
  }

  const scale = Math.max(Math.abs(min), max) || 1;
  const range = max / scale - min / scale || 1;
  const percentage = (value) => ((value / scale - min / scale) / range) * 100;
  const zero = percentage(0);
  const vertical = variant === "columns";
  const ChartList = vertical ? Columns : Series;
  const ChartTrack = vertical ? ColumnTrack : Track;
  const ChartValue = vertical ? ScreenReaderValue : Value;

  return (
    <Figure aria-label={label}>
      {title && <figcaption>{title}</figcaption>}
      {entries.length ? (
        <ChartList role="list">
          {entries.map(({ id, label, value }) => {
            const position = percentage(value);

            return (
              <li
                key={id ?? label}
                title={vertical ? `${label} ${formatValue(value)}` : undefined}
              >
                {!vertical && <span>{label}</span>}
                <ChartTrack
                  aria-hidden="true"
                  style={{
                    "--chart-zero": `${zero}%`,
                    "--chart-offset": `${Math.min(zero, position)}%`,
                    "--chart-length": `${Math.abs(position - zero)}%`,
                  }}
                />
                {vertical && <span>{label}</span>}
                <ChartValue>{formatValue(value)}</ChartValue>
              </li>
            );
          })}
        </ChartList>
      ) : (
        <p>{emptyMessage}</p>
      )}
    </Figure>
  );
}
