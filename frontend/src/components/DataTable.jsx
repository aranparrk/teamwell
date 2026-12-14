import styled from "styled-components";

const TableContainer = styled.div`
  overflow-x: auto;
`;

const Table = styled.table`
  width: 100%;
  border-collapse: collapse;
  text-align: left;

  th,
  td {
    padding: 12px;
    border-bottom: 1px solid #e7e3f1;
  }

  th {
    background-color: #f8faff;
    font-weight: 600;
  }
`;

const EmptyCell = styled.td`
  text-align: center;
  color: #675f7a;
`;

export default function DataTable({
  label,
  columns,
  rows,
  getRowKey = (row) => row.id,
  emptyMessage = "표시할 데이터가 없어요.",
}) {
  return (
    <TableContainer>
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
