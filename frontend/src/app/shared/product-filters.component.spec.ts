import { TestBed } from '@angular/core/testing';
import { ProductFiltersComponent } from './product-filters.component';
import { FiltroProductos } from '../core/models';

describe('Comunicación del componente de filtros', () => {
  it('recibe categorías del padre y emite la selección completa', async () => {
    const fixture=TestBed.createComponent(ProductFiltersComponent);
    fixture.componentRef.setInput('categorias',[{id:7,nombre:'Carnes',activo:true}]);fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Carnes');
    const changes:FiltroProductos[]=[];
    fixture.componentInstance.cambio.subscribe(value=>changes.push(value));
    fixture.componentInstance.form.setValue({q:'pollo',categoriaId:7,activo:true});
    await new Promise(resolve=>setTimeout(resolve,300));
    expect(changes).toEqual([{q:'pollo',categoriaId:7,activo:true}]);
  });
});
