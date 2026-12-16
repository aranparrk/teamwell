import styled from "styled-components";

const TableContainer = styled.div`
  overflow-x: auto;
  margin-inline: ${({ $bleed }) => ($bleed ? "calc(-1 * var(--card-padding, 0px))" : 0)};
`;

const Table = styled.table`
  width: 100%;
  border-collapse: collapse;
  text-align: left;

  white-space: nowrap;

  th,
  td {
    padding: var(--space-sm) var(--space-card);
    border-block-end: 1px solid var(--color-panel-line);
  }

  th {
    height: var(--layout-input-height);
    border-block-start: 1px solid var(--color-panel-line);
    background: var(--color-surface-tint);
    color: var(--color-text-caption);
    font-size: var(--font-size-table-head);
    font-weight: var(--font-weight-medium);
  }

  td {
    height: calc(var(--layout-button-lg-height) + 1px);
    padding-block: calc(var(--space-md) / 2);
    color: var(--color-text-secondary);
    font-size: var(--font-size-caption);
  }

  td:first-child {
    color: var(--color-text-strong);
    font-weight: var(--font-weight-semibold);
  }
`;

const EmptyCell = styled.td`
  text-align: center;
  color: var(--color-text-muted);
`;

export default function DataTable({
  label,
  columns,
  rows,
  bleed = false,
  getRowKey = (row) => row.id,
  emptyMessage = "표시할 데이터가 없어요.",
}) {
  return (
    <TableContainer
      $bleed={bleed}
      tabIndex={0}
      role="region"
      aria-label={label}
    >
      <Table aria-label={label}>
        <thead>
          <tr>
            {columns.map(({ key, header }) => (
              <th key={key} scope="col">
                {header}
              </th>
            ))}
          </tr>
        </thead>

        <tbody>
          {rows.map((row) => (
            <tr key={getRowKey(row)}>
              {columns.map(({ key, render }) => (
                <td key={key}>{render ? render(row) : row[key]}</td>
              ))}
            </tr>
          ))}

          {rows.length === 0 && (
            <tr>
              <EmptyCell colSpan={columns.length}>{emptyMessage}</EmptyCell>
            </tr>
          )}
        </tbody>
      </Table>
    </TableContainer>
  );
}
