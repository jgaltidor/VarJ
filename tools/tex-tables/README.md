# Rendering the LaTeX tables

`ui.InferStats --texout <file>` and `ui.TexTable` write the paper's tables as a LaTeX fragment. `main.tex` wraps a fragment named `table.tex` (with the macros in `mymacros.tex`) into a document:

```
cp <your table>.tex tools/tex-tables/table.tex
cd tools/tex-tables && make      # pdflatex main.tex -> main.pdf
```

`scripts/experiments.py run` writes one fragment per library and mode (`<Library>/sig.tex`, `bodies.tex`).
