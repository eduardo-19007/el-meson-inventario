import { Component, input, output } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { Categoria, FiltroProductos } from '../core/models';

@Component({
  selector: 'app-product-filters',
  imports: [ReactiveFormsModule],
  template: `
    <form [formGroup]="form" class="filters" aria-label="Filtros de productos" (submit)="$event.preventDefault()">
      <label>Buscar<input type="search" formControlName="q" maxlength="120" placeholder="Código o nombre" /></label>
      <label>Categoría<select formControlName="categoriaId"><option [ngValue]="null">Todas</option>
        @for (item of categorias(); track item.id) { <option [ngValue]="item.id">{{ item.nombre }}</option> }
      </select></label>
      <label>Estado<select formControlName="activo"><option [ngValue]="null">Todos</option>
        <option [ngValue]="true">Activos</option><option [ngValue]="false">Inactivos</option>
      </select></label>
    </form>`,
  styles: `.filters { display:flex; gap:12px; flex-wrap:wrap; padding:16px; }
    label { display:grid; gap:6px; flex:1 1 160px; }`
})
export class ProductFiltersComponent {
  readonly categorias = input<Categoria[]>([]);
  readonly cambio = output<FiltroProductos>();
  readonly form = new FormGroup({
    q: new FormControl('', { nonNullable: true }),
    categoriaId: new FormControl<number | null>(null),
    activo: new FormControl<boolean | null>(null)
  });
  constructor() {
    this.form.valueChanges.pipe(debounceTime(250), distinctUntilChanged((a,b) => JSON.stringify(a) === JSON.stringify(b)),
      takeUntilDestroyed()).subscribe(() => this.cambio.emit(this.form.getRawValue()));
  }
}
