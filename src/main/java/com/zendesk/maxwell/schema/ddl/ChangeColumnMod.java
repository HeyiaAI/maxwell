package com.zendesk.maxwell.schema.ddl;

import com.zendesk.maxwell.schema.Table;
import com.zendesk.maxwell.schema.columndef.ColumnDef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

class ChangeColumnMod extends ColumnMod {
	static final Logger LOGGER = LoggerFactory.getLogger(ChangeColumnMod.class);

	public ColumnDef definition;
	public ColumnPosition position;

	public ChangeColumnMod(String name, ColumnDef d, ColumnPosition position ) {
		super(name);
		this.definition = d;
		this.position = position;
	}

	@Override
	public void apply(Table table, List<DeferredPositionUpdate> deferred) throws InvalidSchemaError {
		// ┌──────────────────────────────────────────────────────────────────┐
		// │  HEY.IA PATCH — fork heyiaai/maxwell:1.44.1-tolerante-3 (PP233) │
		// │  Aplicado em 2026-06-19 por Mac (sessao Luciana Hey.IA).         │
		// │  Cravado no Radar como PP233.                                     │
		// │                                                                   │
		// │  POR QUE PATCHAMOS                                                │
		// │  O upstream chama `originalIndex(table)` aqui (linha 20). Esse   │
		// │  helper de ColumnMod faz `throw InvalidSchemaError` quando a    │
		// │  coluna referenciada pelo CHANGE nao existe no schema cache.    │
		// │  Caso real cliente Pelanda (Mysoft, MySQL 5.6.46): binlog 566   │
		// │  posicao 687468081 traz `ALTER TABLE cad_produto CHANGE         │
		// │  controle_vencimento ...` mas `controle_vencimento` ja tinha    │
		// │  sido removida em DDL anterior. Maxwell explode em loop, CDC    │
		// │  da Pelanda para por completo (13x restarts medido 2026-06-19). │
		// │                                                                   │
		// │  POR QUE EH SEGURO TRATAR                                         │
		// │  1. Coerente com `RemoveColumnMod.apply` que ja faz exatamente  │
		// │     isso — `return` gracioso quando `findColumnIndex == -1`.    │
		// │  2. Semantica: CHANGE em coluna que nao existe eh no-op honesto │
		// │     — nao tem o que renomear/modificar.                          │
		// │  3. Mesma defesa do PP226 (PK fantasma) e PP229 (AFTER coluna   │
		// │     fantasma). Sempre que o binlog traz referencia a coluna ja  │
		// │     removida, a estrategia eh logar e seguir.                    │
		// │  4. Posicao da coluna NAO afeta correcao do dado downstream:    │
		// │     o MV do ClickHouse usa JSONExtract por NOME, nao por indice.│
		// │                                                                   │
		// │  EFEITO                                                           │
		// │  Em vez de matar o processo, loga linha estilo:                  │
		// │    [hey.ia patch PP233] CHANGE COLUMN aponta pra coluna         │
		// │    inexistente: tabela=X.Y, coluna=A — no-op gracioso,           │
		// │    replicacao prossegue.                                          │
		// │  Replicacao das outras tabelas e dos proximos eventos segue OK. │
		// └──────────────────────────────────────────────────────────────────┘
		int idx = table.findColumnIndex(name);

		if ( idx == -1 ) {
			LOGGER.warn(
				"[hey.ia patch PP233] CHANGE COLUMN aponta pra coluna inexistente: " +
				"tabela=" + table.database + "." + table.getName() +
				", coluna=" + name +
				" — no-op gracioso, replicacao prossegue."
			);
			return;
		}

		table.changeColumn(idx, position, definition, deferred);
	}
}

